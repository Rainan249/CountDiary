package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.RecordQueryRequest;
import com.rainan.ledger.dto.RecordSaveRequest;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.vo.PageVO;
import com.rainan.ledger.vo.RecordExportRow;
import com.rainan.ledger.vo.RecordVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecordService {

    private static final int MAX_PAGE_SIZE = 200;

    private final BizRecordMapper recordMapper;
    private final BizCategoryMapper categoryMapper;

    public PageVO<RecordVO> page(RecordQueryRequest query) {
        int pageNo = query.getPage() == null ? 1 : query.getPage();
        int pageSize = query.getSize() == null ? 10 : query.getSize();
        if (pageNo < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(400, "分页参数不合法");
        }

        Long userId = UserContext.requireCurrentUserId();
        IPage<BizRecord> result = recordMapper.selectPage(
                new Page<>(pageNo, pageSize), buildWrapper(query, userId));
        Map<Long, BizCategory> categories = loadCategories(result.getRecords());
        List<RecordVO> list = result.getRecords().stream()
                .map(record -> RecordVO.from(record, categories.get(record.getCategoryId())))
                .toList();
        return new PageVO<>(result.getTotal(), result.getCurrent(), result.getSize(), list);
    }

    public Long create(RecordSaveRequest request) {
        BizCategory category = requireCategory(request.getCategoryId());
        requireTypeMatches(request.getType(), category);

        BizRecord record = new BizRecord();
        record.setUserId(UserContext.requireCurrentUserId());
        record.setCategoryId(request.getCategoryId());
        record.setType(request.getType());
        record.setAmount(LedgerMath.money(request.getAmount()));
        record.setRecordDate(request.getRecordDate());
        record.setRemark(request.getRemark() == null ? "" : request.getRemark());
        record.setSource(0);
        recordMapper.insert(record);
        return record.getId();
    }

    public void update(Long id, RecordSaveRequest request) {
        BizRecord record = requireOwnedRecord(id);
        BizCategory category = requireCategory(request.getCategoryId());
        requireTypeMatches(request.getType(), category);

        record.setCategoryId(request.getCategoryId());
        record.setType(request.getType());
        record.setAmount(LedgerMath.money(request.getAmount()));
        record.setRecordDate(request.getRecordDate());
        record.setRemark(request.getRemark() == null ? "" : request.getRemark());
        recordMapper.updateById(record);
    }

    public void delete(Long id) {
        BizRecord record = requireOwnedRecord(id);
        recordMapper.deleteById(record.getId());
    }

    public List<RecordExportRow> listForExport(RecordQueryRequest query) {
        Long userId = UserContext.requireCurrentUserId();
        List<BizRecord> records = recordMapper.selectList(buildWrapper(query, userId));
        Map<Long, BizCategory> categories = loadCategories(records);
        return records.stream().map(record -> toExportRow(record, categories.get(record.getCategoryId())))
                .toList();
    }

    private LambdaQueryWrapper<BizRecord> buildWrapper(RecordQueryRequest query, Long userId) {
        if (query.getType() != null && query.getType() != 1 && query.getType() != 2) {
            throw new BusinessException(400, "type 仅支持 1（支出）或 2（收入）");
        }
        if (query.getStartDate() != null && query.getEndDate() != null
                && query.getStartDate().isAfter(query.getEndDate())) {
            throw new BusinessException(400, "开始日期不能晚于结束日期");
        }

        LambdaQueryWrapper<BizRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(BizRecord::getUserId, userId);
        if (query.getStartDate() != null) {
            wrapper.ge(BizRecord::getRecordDate, query.getStartDate());
        }
        if (query.getEndDate() != null) {
            wrapper.le(BizRecord::getRecordDate, query.getEndDate());
        }
        if (query.getType() != null) {
            wrapper.eq(BizRecord::getType, query.getType());
        }
        if (query.getCategoryId() != null) {
            wrapper.eq(BizRecord::getCategoryId, query.getCategoryId());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            wrapper.like(BizRecord::getRemark, query.getKeyword().trim());
        }
        wrapper.orderByDesc(BizRecord::getRecordDate).orderByDesc(BizRecord::getId);
        return wrapper;
    }

    private BizCategory requireCategory(Long categoryId) {
        BizCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(400, "分类不存在");
        }
        return category;
    }

    private void requireTypeMatches(Integer type, BizCategory category) {
        if (!category.getType().equals(type)) {
            throw new BusinessException(400, "收支类型与分类不匹配");
        }
    }

    private BizRecord requireOwnedRecord(Long id) {
        BizRecord record = recordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(400, "账单不存在");
        }
        if (!record.getUserId().equals(UserContext.requireCurrentUserId())) {
            throw new BusinessException(403, "无权操作该账单");
        }
        return record;
    }

    private Map<Long, BizCategory> loadCategories(List<BizRecord> records) {
        List<Long> categoryIds = records.stream().map(BizRecord::getCategoryId).distinct().toList();
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        return categoryMapper.selectBatchIds(categoryIds).stream()
                .collect(Collectors.toMap(BizCategory::getId, Function.identity()));
    }

    private RecordExportRow toExportRow(BizRecord record, BizCategory category) {
        RecordExportRow row = new RecordExportRow();
        row.setDate(record.getRecordDate().toString());
        row.setTypeName(record.getType() == 1 ? "支出" : "收入");
        row.setCategoryName(category != null ? category.getName() : "");
        row.setAmount(LedgerMath.money(record.getAmount()));
        row.setSourceName(sourceName(record.getSource()));
        row.setRemark(record.getRemark() == null ? "" : record.getRemark());
        return row;
    }

    private String sourceName(Integer source) {
        if (source == null) {
            return "手动录入";
        }
        return switch (source) {
            case 1 -> "固定模板生成";
            case 2 -> "AI助手记账";
            default -> "手动录入";
        };
    }
}
