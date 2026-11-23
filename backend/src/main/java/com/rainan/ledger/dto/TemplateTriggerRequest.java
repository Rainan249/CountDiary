package com.rainan.ledger.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
public class TemplateTriggerRequest {

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate recordDate;
}
