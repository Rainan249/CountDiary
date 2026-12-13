package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ReceiptUploadVO {

    private String receiptPath;
    private String previewUrl;
}
