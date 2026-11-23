package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class PageVO<T> {

    private Long total;
    private Long page;
    private Long size;
    private List<T> list;
}
