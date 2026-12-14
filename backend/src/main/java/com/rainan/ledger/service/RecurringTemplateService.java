package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.TemplateSaveRequest;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.entity.BizRecurringTemplate;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.mapper.BizRecurringTemplateMapper;
import com.rainan.ledger.vo.TemplateVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecurringTemplateService {

    private static final int REMARK_MAX_LENGTH = 200;

    private final BizRecurringTemplateMapper templateMapper;
    private final BizCategoryMapper categoryMapper;
    private final BizRecordMapper recordMapper;
    private final UserActivityService userActivityService;

    public List<TemplateVO> list() {
        Long userId = UserContext.requireCurrentUserId();
        List<BizRecurringTemplate> templates = templateMapper.selectList(
                Wrappers.<BizRecurringTemplate>lambdaQuery()
                        .eq(BizRecurringTemplate::getUserId, userId)
                        .orderByAsc(BizRecurringTemplate::getId));
        Map<Long, BizCategory> categories = loadCategories(templates);
        return templates.stream()
                .map(template -> TemplateVO.from(template, categories.get(template.getCategoryId())))
                .toList();
    }

    public Long create(TemplateSaveRequest request) {
        requireExpenseCategory(request.getCategoryId());
        BizRecurringTemplate template = new BizRecurringTemplate();
        template.setUserId(UserContext.requireCurrentUserId());
        applyRequest(template, request);
        templateMapper.insert(template);
        return template.getId();
    }

    public void update(Long id, TemplateSaveRequest request) {
        BizRecurringTemplate template = requireOwnedTemplate(id);
        requireExpenseCategory(request.getCategoryId());
        applyRequest(template, request);
        templateMapper.updateById(template);
    }

    public void delete(Long id) {
        BizRecurringTemplate template = requireOwnedTemplate(id);
        templateMapper.deleteById(template.getId());
    }

    /**
     * 手动一键入账：不受 lastGeneratedMonth 限制，可随时补录；
     * 若入账月份不早于已记录月份，同步推进 lastGeneratedMonth，避免当月待办提醒反复展示或定时任务重复入账。
     */
    @Transactional
    public Long trigger(Long id, LocalDate recordDate) {
        BizRecurringTemplate template = requireOwnedTemplate(id);
        LocalDate effectiveDate = recordDate != null ? recordDate : LocalDate.now();
        BizRecord record = buildRecord(template, effectiveDate);
        recordMapper.insert(record);

        String targetMonth = YearMonth.from(effectiveDate).toString();
        String prevMonth = template.getLastGeneratedMonth();
        if (prevMonth == null || targetMonth.compareTo(prevMonth) > 0) {
            template.setLastGeneratedMonth(targetMonth);
            template.setUpdatedAt(LocalDateTime.now());
            templateMapper.updateById(template);
        }

        userActivityService.touch(template.getUserId());
        return record.getId();
    }

    /**
     * 定时任务入口：先原子占位 lastGeneratedMonth 保证并发幂等，再读取最新模板入账。
     */
    @Transactional
    public Long generateScheduledRecord(BizRecurringTemplate template, LocalDate today) {
        YearMonth month = YearMonth.from(today);
        String monthText = month.toString();
        if (monthText.equals(template.getLastGeneratedMonth())) {
            return null;
        }
        int dueDay = Math.min(template.getBillingDay(), month.lengthOfMonth());
        if (today.getDayOfMonth() < dueDay) {
            return null;
        }

        int updated = templateMapper.update(null, Wrappers.<BizRecurringTemplate>lambdaUpdate()
                .eq(BizRecurringTemplate::getId, template.getId())
                .eq(BizRecurringTemplate::getAutoGenerate, 1)
                .and(wrapper -> wrapper.isNull(BizRecurringTemplate::getLastGeneratedMonth)
                        .or()
                        .ne(BizRecurringTemplate::getLastGeneratedMonth, monthText))
                .set(BizRecurringTemplate::getLastGeneratedMonth, monthText)
                .set(BizRecurringTemplate::getUpdatedAt, LocalDateTime.now()));
        if (updated != 1) {
            return null;
        }

        BizRecurringTemplate fresh = templateMapper.selectById(template.getId());
        if (fresh == null) {
            return null;
        }
        int freshDueDay = Math.min(fresh.getBillingDay(), month.lengthOfMonth());
        if (today.getDayOfMonth() < freshDueDay) {
            templateMapper.update(null, Wrappers.<BizRecurringTemplate>lambdaUpdate()
                    .eq(BizRecurringTemplate::getId, template.getId())
                    .set(BizRecurringTemplate::getLastGeneratedMonth, template.getLastGeneratedMonth())
                    .set(BizRecurringTemplate::getUpdatedAt, LocalDateTime.now()));
            return null;
        }

        BizRecord record = buildRecord(fresh, month.atDay(freshDueDay));
        recordMapper.insert(record);
        return record.getId();
    }

    private void applyRequest(BizRecurringTemplate template, TemplateSaveRequest request) {
        template.setCategoryId(request.getCategoryId());
        template.setTitle(request.getTitle());
        template.setAmount(LedgerMath.money(request.getAmount()));
        template.setBillingDay(request.getBillingDay());
        template.setAutoGenerate(request.getAutoGenerate());
        template.setRemark(request.getRemark() == null ? "" : request.getRemark());
    }

    private BizRecord buildRecord(BizRecurringTemplate template, LocalDate recordDate) {
        BizRecord record = new BizRecord();
        record.setUserId(template.getUserId());
        record.setCategoryId(template.getCategoryId());
        record.setType(1);
        record.setAmount(LedgerMath.money(template.getAmount()));
        record.setRecordDate(recordDate);
        record.setRemark(fixedRemark(template));
        record.setSource(1);
        return record;
    }

    private String fixedRemark(BizRecurringTemplate template) {
        String remark = "[固定支出] " + template.getTitle();
        if (template.getRemark() != null && !template.getRemark().isBlank()) {
            remark = remark + " " + template.getRemark();
        }
        return remark.length() > REMARK_MAX_LENGTH ? remark.substring(0, REMARK_MAX_LENGTH) : remark;
    }

    private BizCategory requireExpenseCategory(Long categoryId) {
        Long userId = UserContext.requireCurrentUserId();
        BizCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(400, "分类不存在");
        }
        if (category.getUserId() != null && !category.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权使用该分类");
        }
        if (category.getType() != 1) {
            throw new BusinessException(400, "固定支出模板仅支持支出类分类");
        }
        return category;
    }

    private BizRecurringTemplate requireOwnedTemplate(Long id) {
        BizRecurringTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw new BusinessException(400, "固定支出模板不存在");
        }
        if (!template.getUserId().equals(UserContext.requireCurrentUserId())) {
            throw new BusinessException(403, "无权操作该固定支出模板");
        }
        return template;
    }

    private Map<Long, BizCategory> loadCategories(List<BizRecurringTemplate> templates) {
        List<Long> categoryIds = templates.stream().map(BizRecurringTemplate::getCategoryId).distinct().toList();
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        return categoryMapper.selectBatchIds(categoryIds).stream()
                .collect(Collectors.toMap(BizCategory::getId, Function.identity()));
    }
}
