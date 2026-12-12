package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.ChatRequest;
import com.rainan.ledger.dto.DiagnosisRequest;
import com.rainan.ledger.dto.BudgetSuggestionRequest;
import com.rainan.ledger.dto.QuickRecordRequest;
import com.rainan.ledger.service.AiBudgetSuggestionService;
import com.rainan.ledger.service.AiChatService;
import com.rainan.ledger.service.AiDiagnosisService;
import com.rainan.ledger.service.AiQuickRecordService;
import com.rainan.ledger.vo.BudgetSuggestionVO;
import com.rainan.ledger.vo.DiagnosisReportVO;
import com.rainan.ledger.vo.RecordVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiChatService aiChatService;
    private final AiDiagnosisService aiDiagnosisService;
    private final AiBudgetSuggestionService aiBudgetSuggestionService;
    private final AiQuickRecordService aiQuickRecordService;

    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chat(@Valid @RequestBody ChatRequest request) {
        // 必须在进入异步流之前捕获，流式线程没有 ThreadLocal 上下文
        Long userId = UserContext.requireCurrentUserId();
        return aiChatService.chat(userId, request);
    }

    @PostMapping("/diagnosis")
    public Result<DiagnosisReportVO> diagnose(@Valid @RequestBody DiagnosisRequest request) {
        return Result.success(aiDiagnosisService.generate(request));
    }

    @GetMapping("/diagnosis/latest")
    public Result<DiagnosisReportVO> latestDiagnosis(@RequestParam String month) {
        return Result.success(aiDiagnosisService.latest(month));
    }

    @PostMapping("/budget-suggestion")
    public Result<BudgetSuggestionVO> budgetSuggestion(@Valid @RequestBody BudgetSuggestionRequest request) {
        return Result.success(aiBudgetSuggestionService.suggest(request));
    }

    @PostMapping("/quick-record")
    public Result<RecordVO> quickRecord(@Valid @RequestBody QuickRecordRequest request) {
        return Result.success(aiQuickRecordService.parseAndSave(request.getText()));
    }
}
