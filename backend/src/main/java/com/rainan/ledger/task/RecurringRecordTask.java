package com.rainan.ledger.task;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.entity.BizRecurringTemplate;
import com.rainan.ledger.mapper.BizRecurringTemplateMapper;
import com.rainan.ledger.service.RecurringTemplateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * 每日凌晨扫描到期的周期固定支出模板并自动入账。
 * ledger.recurring.cron 仅用于本地联调覆盖执行频率。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecurringRecordTask {

    private final BizRecurringTemplateMapper templateMapper;
    private final RecurringTemplateService templateService;

    @Scheduled(cron = "${ledger.recurring.cron:0 0 1 * * ?}")
    public void generateDueRecords() {
        LocalDate today = LocalDate.now();
        String currentMonth = YearMonth.from(today).toString();

        List<BizRecurringTemplate> templates = templateMapper.selectList(
                Wrappers.<BizRecurringTemplate>lambdaQuery()
                        .eq(BizRecurringTemplate::getAutoGenerate, 1)
                        .and(wrapper -> wrapper.isNull(BizRecurringTemplate::getLastGeneratedMonth)
                                .or()
                                .ne(BizRecurringTemplate::getLastGeneratedMonth, currentMonth)));

        for (BizRecurringTemplate template : templates) {
            try {
                Long recordId = templateService.generateScheduledRecord(template, today);
                if (recordId != null) {
                    log.info("Auto generated recurring record, templateId={}, recordId={}",
                            template.getId(), recordId);
                }
            } catch (RuntimeException e) {
                log.error("Failed to auto generate recurring record, templateId={}", template.getId(), e);
            }
        }
    }
}
