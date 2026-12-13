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
import com.rainan.ledger.vo.ReceiptUploadVO;
import com.rainan.ledger.vo.RecordExportRow;
import com.rainan.ledger.vo.RecordVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecordService {

    private static final int MAX_PAGE_SIZE = 200;
    private static final long MAX_EXPORT_ROWS = 50_000L;

    private final BizRecordMapper recordMapper;
    private final BizCategoryMapper categoryMapper;
    private final UserActivityService userActivityService;
    private final ReceiptStorageService receiptStorageService;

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
        Long userId = UserContext.requireCurrentUserId();
        requireExpenseCategory(request.getCategoryId());
        String receiptPath = receiptStorageService.validateOwnedReceipt(userId, request.getReceiptPath());

        BizRecord record = new BizRecord();
        record.setUserId(userId);
        record.setCategoryId(request.getCategoryId());
        record.setType(1);
        record.setAmount(LedgerMath.money(request.getAmount()));
        record.setRecordDate(request.getRecordDate());
        record.setRemark(request.getRemark() == null ? "" : request.getRemark());
        record.setMoodTag(normalizeMoodTag(request.getMoodTag()));
        record.setReceiptPath(receiptPath);
        record.setSource(0);
        record.setDeleted(0);
        recordMapper.insert(record);
        userActivityService.touch(record.getUserId());
        return record.getId();
    }

    public void update(Long id, RecordSaveRequest request) {
        Long userId = UserContext.requireCurrentUserId();
        BizRecord record = requireOwnedRecord(id);
        requireExpenseCategory(request.getCategoryId());
        String oldReceiptPath = record.getReceiptPath();
        String newReceiptPath = receiptStorageService.validateOwnedReceipt(userId, request.getReceiptPath());

        recordMapper.update(null, Wrappers.<BizRecord>lambdaUpdate()
                .eq(BizRecord::getId, record.getId())
                .eq(BizRecord::getUserId, userId)
                .set(BizRecord::getCategoryId, request.getCategoryId())
                .set(BizRecord::getType, 1)
                .set(BizRecord::getAmount, LedgerMath.money(request.getAmount()))
                .set(BizRecord::getRecordDate, request.getRecordDate())
                .set(BizRecord::getRemark, request.getRemark() == null ? "" : request.getRemark())
                .set(BizRecord::getMoodTag, normalizeMoodTag(request.getMoodTag()))
                .set(BizRecord::getReceiptPath, newReceiptPath)
                .set(BizRecord::getUpdatedAt, LocalDateTime.now()));

        if (oldReceiptPath != null && !Objects.equals(oldReceiptPath, newReceiptPath)) {
            cleanupReceiptIfUnused(oldReceiptPath);
        }
    }

    /**
     * 软删除：将当前用户的正常账单移入回收站。
     */
    public void delete(Long id) {
        BizRecord record = requireOwnedRecord(id);
        LocalDateTime now = LocalDateTime.now();
        int affected = recordMapper.softDelete(record.getId(), record.getUserId(), now, now);
        if (affected == 0) {
            throw new BusinessException(400, "账单不存在或已在回收站中");
        }
    }

    public PageVO<RecordVO> pageTrash(Integer page, Integer size) {
        int pageNo = page == null ? 1 : page;
        int pageSize = size == null ? 10 : size;
        if (pageNo < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(400, "分页参数不合法");
        }

        Long userId = UserContext.requireCurrentUserId();
        long total = recordMapper.countTrash(userId);
        long offset = (long) (pageNo - 1) * pageSize;
        List<BizRecord> records = total == 0 ? List.of() : recordMapper.selectTrashPage(userId, pageSize, offset);
        Map<Long, BizCategory> categories = loadCategories(records);
        List<RecordVO> list = records.stream()
                .map(record -> RecordVO.from(record, categories.get(record.getCategoryId())))
                .toList();
        return new PageVO<>(total, (long) pageNo, (long) pageSize, list);
    }

    public void restore(Long id) {
        BizRecord record = requireOwnedTrashRecord(id);
        int affected = recordMapper.restoreRecord(record.getId(), record.getUserId(), LocalDateTime.now());
        if (affected == 0) {
            throw new BusinessException(400, "回收站中不存在该账单");
        }
    }

    @Transactional
    public void permanentDelete(Long id) {
        BizRecord record = requireOwnedTrashRecord(id);
        int affected = recordMapper.physicalDeleteTrashById(record.getId(), record.getUserId());
        if (affected == 0) {
            throw new BusinessException(400, "回收站中不存在该账单");
        }
        cleanupReceiptIfUnused(record.getReceiptPath());
    }

    @Transactional
    public void clearTrash() {
        Long userId = UserContext.requireCurrentUserId();
        List<BizRecord> trashed = recordMapper.selectAllTrashByUserId(userId);
        if (trashed.isEmpty()) {
            return;
        }
        recordMapper.physicalDeleteAllTrashByUserId(userId);
        trashed.stream()
                .map(BizRecord::getReceiptPath)
                .filter(Objects::nonNull)
                .distinct()
                .forEach(this::cleanupReceiptIfUnused);
    }

    public ReceiptUploadVO uploadReceipt(MultipartFile file) {
        Long userId = UserContext.requireCurrentUserId();
        return receiptStorageService.store(userId, file);
    }

    public ReceiptStorageService.ReceiptResource loadReceipt(String filename) {
        Long userId = UserContext.requireCurrentUserId();
        return receiptStorageService.loadOwnedReceipt(userId, filename);
    }

    public List<RecordExportRow> listForExport(RecordQueryRequest query) {
        Long userId = UserContext.requireCurrentUserId();
        Long count = recordMapper.selectCount(buildFilterWrapper(query, userId));
        if (count != null && count > MAX_EXPORT_ROWS) {
            throw new BusinessException(400, "单次导出记录不能超过 50000 条，请缩小筛选范围");
        }
        List<BizRecord> records = recordMapper.selectList(buildWrapper(query, userId));
        Map<Long, BizCategory> categories = loadCategories(records);
        return records.stream().map(record -> toExportRow(record, categories.get(record.getCategoryId())))
                .toList();
    }

    private LambdaQueryWrapper<BizRecord> buildWrapper(RecordQueryRequest query, Long userId) {
        return buildFilterWrapper(query, userId)
                .orderByDesc(BizRecord::getRecordDate)
                .orderByDesc(BizRecord::getId);
    }

    private LambdaQueryWrapper<BizRecord> buildFilterWrapper(RecordQueryRequest query, Long userId) {
        if (query.getStartDate() != null && query.getEndDate() != null
                && query.getStartDate().isAfter(query.getEndDate())) {
            throw new BusinessException(400, "开始日期不能晚于结束日期");
        }

        LambdaQueryWrapper<BizRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(BizRecord::getUserId, userId)
                .eq(BizRecord::getType, 1);
        if (query.getStartDate() != null) {
            wrapper.ge(BizRecord::getRecordDate, query.getStartDate());
        }
        if (query.getEndDate() != null) {
            wrapper.le(BizRecord::getRecordDate, query.getEndDate());
        }
        if (query.getCategoryId() != null) {
            wrapper.eq(BizRecord::getCategoryId, query.getCategoryId());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            wrapper.like(BizRecord::getRemark, query.getKeyword().trim());
        }
        if (query.getMoodTag() != null && !query.getMoodTag().isBlank()) {
            wrapper.eq(BizRecord::getMoodTag, query.getMoodTag().trim());
        }
        return wrapper;
    }

    private String normalizeMoodTag(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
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
            throw new BusinessException(400, "日常流水仅支持支出类分类");
        }
        return category;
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

    private BizRecord requireOwnedTrashRecord(Long id) {
        BizRecord record = recordMapper.selectTrashById(id);
        if (record == null) {
            throw new BusinessException(400, "回收站中不存在该账单");
        }
        if (!record.getUserId().equals(UserContext.requireCurrentUserId())) {
            throw new BusinessException(403, "无权操作该账单");
        }
        return record;
    }

    private void cleanupReceiptIfUnused(String receiptPath) {
        if (receiptPath == null || receiptPath.isBlank()) {
            return;
        }
        if (recordMapper.countByReceiptPath(receiptPath) == 0) {
            receiptStorageService.deleteIfExists(receiptPath);
        }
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
        row.setCategoryName(category != null ? category.getName() : "");
        row.setAmount(LedgerMath.money(record.getAmount()));
        row.setSourceName(sourceName(record.getSource()));
        row.setRemark(sanitizeExcelCell(record.getRemark()));
        return row;
    }

    private String sanitizeExcelCell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }

    private String sourceName(Integer source) {
        if (source == null) {
            return "手动录入";
        }
        return switch (source) {
            case 1 -> "固定模板生成";
            case 2 -> "AI助手记账";
            case 3 -> "Excel导入";
            default -> "手动录入";
        };
    }
}
