package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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

        LambdaQueryWrapper<BizCategory> query = Wrappers.lambdaQuery();
        if (type != null) {
            query.eq(BizCategory::getType, type);
        }
        query.orderByAsc(BizCategory::getType).orderByAsc(BizCategory::getSortOrder);

        return categoryMapper.selectList(query).stream().map(CategoryVO::from).toList();
    }
}
