package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.vo.CategoryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final BizCategoryMapper categoryMapper;

    public List<CategoryVO> list(Integer type) {
        if (type != null && type != 1 && type != 2) {
            throw new BusinessException(400, "type 仅支持 1（支出）或 2（收入）");
        }
        int resolvedType = type == null ? 1 : type;

        return categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                        .eq(BizCategory::getType, resolvedType)
                        .orderByAsc(BizCategory::getSortOrder))
                .stream().map(CategoryVO::from).toList();
    }
}
