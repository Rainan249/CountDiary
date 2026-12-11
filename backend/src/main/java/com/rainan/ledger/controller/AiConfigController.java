package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.dto.AiConfigSaveRequest;
import com.rainan.ledger.dto.ModelListRequest;
import com.rainan.ledger.service.AiConfigService;
import com.rainan.ledger.vo.AiConfigVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiConfigController {

    private final AiConfigService aiConfigService;

    @GetMapping("/config")
    public Result<AiConfigVO> getConfig() {
        return Result.success(aiConfigService.getConfig());
    }

    @PutMapping("/config")
    public Result<Void> saveConfig(@Valid @RequestBody AiConfigSaveRequest request) {
        aiConfigService.save(request);
        return Result.success();
    }

    @PostMapping("/config/use-default")
    public Result<Void> useDefaultConfig() {
        aiConfigService.useDefaultConfig();
        return Result.success();
    }

    @DeleteMapping("/config")
    public Result<Void> deleteConfig() {
        aiConfigService.deleteUserConfig();
        return Result.success();
    }

    @PostMapping("/models")
    public Result<List<String>> fetchModels(@Valid @RequestBody ModelListRequest request) {
        return Result.success(aiConfigService.fetchModels(request));
    }
}
