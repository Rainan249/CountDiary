package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.dto.TemplateSaveRequest;
import com.rainan.ledger.dto.TemplateTriggerRequest;
import com.rainan.ledger.service.RecurringTemplateService;
import com.rainan.ledger.vo.IdVO;
import com.rainan.ledger.vo.TemplateTriggerVO;
import com.rainan.ledger.vo.TemplateVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/templates")
@RequiredArgsConstructor
public class RecurringTemplateController {

    private final RecurringTemplateService templateService;

    @GetMapping
    public Result<List<TemplateVO>> list() {
        return Result.success(templateService.list());
    }

    @PostMapping
    public Result<IdVO> create(@Valid @RequestBody TemplateSaveRequest request) {
        return Result.success(new IdVO(templateService.create(request)));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody TemplateSaveRequest request) {
        templateService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        templateService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/trigger")
    public Result<TemplateTriggerVO> trigger(@PathVariable Long id,
                                             @RequestBody(required = false) TemplateTriggerRequest request) {
        Long recordId = templateService.trigger(id, request != null ? request.getRecordDate() : null);
        return Result.success(new TemplateTriggerVO(recordId));
    }
}
