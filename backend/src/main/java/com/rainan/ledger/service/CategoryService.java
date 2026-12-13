package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.CategorySaveRequest;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecurringTemplate;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.mapper.BizRecurringTemplateMapper;
import com.rainan.ledger.vo.CategoryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private static final Pattern ICON_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,50}$");
    private static final Pattern COLOR_PATTERN = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    private final BizCategoryMapper categoryMapper;
    private final BizRecordMapper recordMapper;
    private final BizRecurringTemplateMapper templateMapper;

    /**
     * 普通用户查询可用分类：系统分类（user_id IS NULL）+ 当前用户自定义分类。
     */
    public List<CategoryVO> list(Integer type) {
        int resolvedType = resolveTypeOrDefault(type);
        Long userId = UserContext.requireCurrentUserId();
        return listAccessibleByType(userId, resolvedType).stream()
                .map(CategoryVO::from)
                .toList();
    }

    /**
     * 供内部业务（记账、模板、AI）获取指定用户可见的分类实体列表。
     */
    public List<BizCategory> listAccessibleByType(Long userId, int type) {
        return categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                .eq(BizCategory::getType, type)
                .and(w -> w.isNull(BizCategory::getUserId).or().eq(BizCategory::getUserId, userId))
                .orderByDesc(BizCategory::getIsSystem)
                .orderByAsc(BizCategory::getSortOrder)
                .orderByAsc(BizCategory::getId));
    }

    /**
     * 校验分类存在、归属合法（系统分类或当前用户私有分类）且为支出分类。
     */
    public BizCategory requireAccessibleExpenseCategory(Long userId, Long categoryId, String typeErrorMessage) {
        BizCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(400, "分类不存在");
        }
        if (category.getUserId() != null && !category.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权使用该分类");
        }
        if (category.getType() == null || category.getType() != 1) {
            throw new BusinessException(400, typeErrorMessage);
        }
        return category;
    }

    /**
     * 普通用户新增自定义分类。
     */
    public Long createCustom(CategorySaveRequest request) {
        Long userId = UserContext.requireCurrentUserId();
        NormalizedCategory normalized = validateAndNormalize(request);
        ensureNoDuplicateForUser(userId, normalized.type(), normalized.name(), null);

        int sortOrder = normalized.sortOrder() != null
                ? normalized.sortOrder()
                : nextSortOrder(userId, normalized.type());

        BizCategory category = new BizCategory();
        category.setUserId(userId);
        category.setIsSystem(0);
        category.setName(normalized.name());
        category.setType(normalized.type());
        category.setIcon(normalized.icon());
        category.setColor(normalized.color());
        category.setSortOrder(sortOrder);
        categoryMapper.insert(category);
        return category.getId();
    }

    /**
     * 普通用户修改自己的自定义分类。
     */
    public void updateCustom(Long id, CategorySaveRequest request) {
        Long userId = UserContext.requireCurrentUserId();
        BizCategory existing = requireOwnedCustomCategory(id, userId, "系统分类不可修改");
        NormalizedCategory normalized = validateAndNormalize(request);

        if (!Objects.equals(existing.getType(), normalized.type()) && isCategoryReferenced(id)) {
            throw new BusinessException(400, "该分类已被账单或固定支出模板引用，无法修改收支类型");
        }
        ensureNoDuplicateForUser(userId, normalized.type(), normalized.name(), id);

        existing.setName(normalized.name());
        existing.setType(normalized.type());
        existing.setIcon(normalized.icon());
        existing.setColor(normalized.color());
        if (normalized.sortOrder() != null) {
            existing.setSortOrder(normalized.sortOrder());
        }
        categoryMapper.updateById(existing);
    }

    /**
     * 普通用户删除自己的自定义分类（检查正常账单、回收站账单与固定支出模板引用）。
     */
    public void deleteCustom(Long id) {
        Long userId = UserContext.requireCurrentUserId();
        BizCategory existing = requireOwnedCustomCategory(id, userId, "系统分类不可删除");
        ensureNotReferenced(existing.getId());
        categoryMapper.deleteById(existing.getId());
    }

    /**
     * 管理员查询系统分类列表（user_id IS NULL）；type 可选，不传返回全部。
     */
    public List<CategoryVO> listSystem(Integer type) {
        if (type != null && type != 1 && type != 2) {
            throw new BusinessException(400, "type 仅支持 1（支出）或 2（收入）");
        }
        LambdaQueryWrapper<BizCategory> wrapper = Wrappers.<BizCategory>lambdaQuery()
                .isNull(BizCategory::getUserId);
        if (type != null) {
            wrapper.eq(BizCategory::getType, type);
        }
        wrapper.orderByAsc(BizCategory::getType)
                .orderByDesc(BizCategory::getIsSystem)
                .orderByAsc(BizCategory::getSortOrder)
                .orderByAsc(BizCategory::getId);
        return categoryMapper.selectList(wrapper).stream()
                .map(CategoryVO::from)
                .toList();
    }

    /**
     * 管理员新增系统分类（user_id = NULL, is_system = 0）。
     */
    public Long createSystem(CategorySaveRequest request) {
        NormalizedCategory normalized = validateAndNormalize(request);
        ensureNoDuplicateSystem(normalized.type(), normalized.name(), null);

        int sortOrder = normalized.sortOrder() != null
                ? normalized.sortOrder()
                : nextSystemSortOrder(normalized.type());

        BizCategory category = new BizCategory();
        category.setUserId(null);
        category.setIsSystem(0);
        category.setName(normalized.name());
        category.setType(normalized.type());
        category.setIcon(normalized.icon());
        category.setColor(normalized.color());
        category.setSortOrder(sortOrder);
        categoryMapper.insert(category);
        return category.getId();
    }

    /**
     * 管理员修改系统分类（支持修改名称、图标、颜色、排序；核心内置分类或已引用分类不可改 type）。
     */
    public void updateSystem(Long id, CategorySaveRequest request) {
        BizCategory existing = requireSystemCategory(id);
        NormalizedCategory normalized = validateAndNormalize(request);

        boolean isCoreBuiltIn = existing.getIsSystem() != null && existing.getIsSystem() == 1;
        if (!Objects.equals(existing.getType(), normalized.type())) {
            if (isCoreBuiltIn) {
                throw new BusinessException(400, "核心内置分类不可修改收支类型");
            }
            if (isCategoryReferenced(id)) {
                throw new BusinessException(400, "该分类已被账单或固定支出模板引用，无法修改收支类型");
            }
        }
        ensureNoDuplicateSystem(normalized.type(), normalized.name(), id);

        existing.setName(normalized.name());
        existing.setType(normalized.type());
        existing.setIcon(normalized.icon());
        existing.setColor(normalized.color());
        if (normalized.sortOrder() != null) {
            existing.setSortOrder(normalized.sortOrder());
        }
        categoryMapper.updateById(existing);
    }

    /**
     * 管理员删除系统分类（禁止删除 is_system = 1 核心内置分类与被引用分类）。
     */
    public void deleteSystem(Long id) {
        BizCategory existing = requireSystemCategory(id);
        if (existing.getIsSystem() != null && existing.getIsSystem() == 1) {
            throw new BusinessException(400, "核心内置分类不可删除");
        }
        ensureNotReferenced(existing.getId());
        categoryMapper.deleteById(existing.getId());
    }

    private record NormalizedCategory(String name, int type, String icon, String color, Integer sortOrder) {
    }

    private NormalizedCategory validateAndNormalize(CategorySaveRequest request) {
        if (request == null) {
            throw new BusinessException(400, "分类参数不能为空");
        }
        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.isEmpty()) {
            throw new BusinessException(400, "分类名称不能为空");
        }
        if (name.length() > 20) {
            throw new BusinessException(400, "分类名称最长 20 个字符");
        }
        Integer type = request.getType();
        if (type == null || (type != 1 && type != 2)) {
            throw new BusinessException(400, "收支类型仅支持 1（支出）或 2（收入）");
        }
        String icon = request.getIcon() == null ? "" : request.getIcon().trim();
        if (!ICON_PATTERN.matcher(icon).matches()) {
            throw new BusinessException(400, "图标标识格式不合法");
        }
        String color = request.getColor() == null ? "" : request.getColor().trim();
        if (!COLOR_PATTERN.matcher(color).matches()) {
            throw new BusinessException(400, "颜色需为 #RRGGBB 六位十六进制格式");
        }
        Integer sortOrder = request.getSortOrder();
        if (sortOrder != null && (sortOrder < 0 || sortOrder > 9999)) {
            throw new BusinessException(400, "排序值需在 0-9999 之间");
        }
        return new NormalizedCategory(name, type, icon, color.toUpperCase(), sortOrder);
    }

    private int resolveTypeOrDefault(Integer type) {
        if (type != null && type != 1 && type != 2) {
            throw new BusinessException(400, "type 仅支持 1（支出）或 2（收入）");
        }
        return type == null ? 1 : type;
    }

    private BizCategory requireOwnedCustomCategory(Long id, Long userId, String systemMessage) {
        BizCategory category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BusinessException(400, "分类不存在");
        }
        if (category.getUserId() == null) {
            throw new BusinessException(403, systemMessage);
        }
        if (!category.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权操作该分类");
        }
        return category;
    }

    private BizCategory requireSystemCategory(Long id) {
        BizCategory category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BusinessException(400, "分类不存在");
        }
        if (category.getUserId() != null) {
            throw new BusinessException(400, "仅支持管理系统分类");
        }
        return category;
    }

    private void ensureNoDuplicateForUser(Long userId, int type, String name, Long excludeId) {
        LambdaQueryWrapper<BizCategory> wrapper = Wrappers.<BizCategory>lambdaQuery()
                .eq(BizCategory::getType, type)
                .eq(BizCategory::getName, name)
                .and(w -> w.isNull(BizCategory::getUserId).or().eq(BizCategory::getUserId, userId));
        if (excludeId != null) {
            wrapper.ne(BizCategory::getId, excludeId);
        }
        if (categoryMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(400, "同类型下已存在同名分类");
        }
    }

    private void ensureNoDuplicateSystem(int type, String name, Long excludeId) {
        LambdaQueryWrapper<BizCategory> wrapper = Wrappers.<BizCategory>lambdaQuery()
                .isNull(BizCategory::getUserId)
                .eq(BizCategory::getType, type)
                .eq(BizCategory::getName, name);
        if (excludeId != null) {
            wrapper.ne(BizCategory::getId, excludeId);
        }
        if (categoryMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(400, "系统分类中已存在同名分类");
        }
    }

    private boolean isCategoryReferenced(Long categoryId) {
        if (recordMapper.countAllByCategoryId(categoryId) > 0) {
            return true;
        }
        Long templateRefs = templateMapper.selectCount(Wrappers.<BizRecurringTemplate>lambdaQuery()
                .eq(BizRecurringTemplate::getCategoryId, categoryId));
        return templateRefs != null && templateRefs > 0;
    }

    private void ensureNotReferenced(Long categoryId) {
        if (recordMapper.countAllByCategoryId(categoryId) > 0) {
            throw new BusinessException(400, "该分类已被账单（含回收站）引用，无法删除");
        }
        Long templateRefs = templateMapper.selectCount(Wrappers.<BizRecurringTemplate>lambdaQuery()
                .eq(BizRecurringTemplate::getCategoryId, categoryId));
        if (templateRefs != null && templateRefs > 0) {
            throw new BusinessException(400, "该分类已被固定支出模板引用，无法删除");
        }
    }

    private int nextSortOrder(Long userId, int type) {
        List<BizCategory> list = listAccessibleByType(userId, type);
        return list.stream()
                .map(BizCategory::getSortOrder)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0) + 1;
    }

    private int nextSystemSortOrder(int type) {
        List<BizCategory> list = categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                .isNull(BizCategory::getUserId)
                .eq(BizCategory::getType, type));
        return list.stream()
                .map(BizCategory::getSortOrder)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0) + 1;
    }
}
