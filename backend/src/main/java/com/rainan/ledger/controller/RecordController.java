package com.rainan.ledger.controller;

import com.alibaba.excel.EasyExcel;
import com.rainan.ledger.common.Result;
import com.rainan.ledger.dto.RecordQueryRequest;
import com.rainan.ledger.dto.RecordSaveRequest;
import com.rainan.ledger.service.ReceiptStorageService;
import com.rainan.ledger.service.RecordImportService;
import com.rainan.ledger.service.RecordService;
import com.rainan.ledger.vo.IdVO;
import com.rainan.ledger.vo.PageVO;
import com.rainan.ledger.vo.ReceiptUploadVO;
import com.rainan.ledger.vo.RecordExportRow;
import com.rainan.ledger.vo.RecordImportResultVO;
import com.rainan.ledger.vo.RecordVO;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RestController
@RequestMapping("/api/v1/records")
@RequiredArgsConstructor
public class RecordController {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final RecordService recordService;
    private final RecordImportService recordImportService;

    @GetMapping
    public Result<PageVO<RecordVO>> page(@ModelAttribute RecordQueryRequest query) {
        return Result.success(recordService.page(query));
    }

    @PostMapping
    public Result<IdVO> create(@Valid @RequestBody RecordSaveRequest request) {
        return Result.success(new IdVO(recordService.create(request)));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody RecordSaveRequest request) {
        recordService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        recordService.delete(id);
        return Result.success();
    }

    @GetMapping("/trash")
    public Result<PageVO<RecordVO>> trash(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size) {
        return Result.success(recordService.pageTrash(page, size));
    }

    @PostMapping("/{id}/restore")
    public Result<Void> restore(@PathVariable Long id) {
        recordService.restore(id);
        return Result.success();
    }

    @DeleteMapping("/{id}/permanent")
    public Result<Void> permanentDelete(@PathVariable Long id) {
        recordService.permanentDelete(id);
        return Result.success();
    }

    @DeleteMapping("/trash")
    public Result<Void> clearTrash() {
        recordService.clearTrash();
        return Result.success();
    }

    @PostMapping(value = "/receipt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<ReceiptUploadVO> uploadReceipt(@RequestParam("file") MultipartFile file) {
        return Result.success(recordService.uploadReceipt(file));
    }

    @GetMapping("/receipts/{filename}")
    public ResponseEntity<Resource> previewReceipt(@PathVariable String filename) {
        ReceiptStorageService.ReceiptResource receipt = recordService.loadReceipt(filename);
        return ResponseEntity.ok()
                .contentType(receipt.mediaType())
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + receipt.filename() + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(receipt.resource());
    }

    @GetMapping("/import-template")
    public void downloadImportTemplate(HttpServletResponse response) throws IOException {
        String filename = "CountDiary_import_template.xlsx";
        response.setContentType(XLSX_CONTENT_TYPE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        recordImportService.writeImportTemplate(response.getOutputStream());
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<RecordImportResultVO> importRecords(@RequestParam("file") MultipartFile file) {
        return Result.success(recordImportService.importExcel(file));
    }

    @GetMapping("/export")
    public void export(@ModelAttribute RecordQueryRequest query, HttpServletResponse response) throws IOException {
        List<RecordExportRow> rows = recordService.listForExport(query);
        String filename = "CountDiary_export_" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx";

        response.setContentType(XLSX_CONTENT_TYPE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        EasyExcel.write(response.getOutputStream(), RecordExportRow.class)
                .sheet("账单流水")
                .doWrite(rows);
    }
}
