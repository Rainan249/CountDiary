package com.rainan.ledger.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rainan.ledger.ai.DynamicChatClientFactory;
import com.rainan.ledger.ai.LedgerAiTools;
import com.rainan.ledger.dto.ChatRequest;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.vo.RecordVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatService {

    private static final Pattern HAS_AMOUNT_PATTERN = Pattern.compile("\\d+(?:\\.\\d{1,2})?");
    private static final List<String> VAULT_OR_QUERY_KEYWORDS = List.of(
            "小金库", "存进", "存入", "奖学金", "兼职", "赚了", "收到红包", "闲鱼",
            "多少", "还剩", "预算", "查", "看看", "总结", "复盘", "统计", "分析", "?", "？");
    private static final List<String> REPLY_CONFIRM_KEYWORDS = List.of(
            "已帮你记录", "已记录", "已入账", "已存入日常流水", "记账成功", "记好了", "已记入", "帮你记好了");

    private final DynamicChatClientFactory chatClientFactory;
    private final ChatMemory chatMemory;
    private final BizRecordMapper recordMapper;
    private final BizCategoryMapper categoryMapper;
    private final BudgetService budgetService;
    private final VaultService vaultService;
    private final UserActivityService userActivityService;
    private final AiQuickRecordService aiQuickRecordService;
    private final ObjectMapper objectMapper;

    /**
     * 在进入流式响应前已拿到 userId；工具对象按请求实例化，避免异步线程丢失 ThreadLocal。
     */
    public Flux<String> chat(Long userId, ChatRequest request) {
        ChatClient chatClient = chatClientFactory.create(userId);
        LedgerAiTools tools = new LedgerAiTools(userId, recordMapper, categoryMapper, budgetService,
                vaultService, userActivityService, objectMapper);
        String memoryConversationId = userId + ":" + request.getConversationId();
        MessageChatMemoryAdvisor memoryAdvisor = MessageChatMemoryAdvisor.builder(chatMemory).build();
        StringBuilder replyBuffer = new StringBuilder();

        Flux<String> textFrames = chatClient.prompt()
                .user(request.getMessage())
                .tools(tools)
                .advisors(spec -> spec.advisors(memoryAdvisor)
                        .param(ChatMemory.CONVERSATION_ID, memoryConversationId))
                .stream()
                .content()
                .doOnNext(replyBuffer::append)
                .map(this::textFrame)
                .doOnError(error -> log.error("AI chat stream failed, userId={}", userId, error))
                .onErrorResume(error -> Flux.just(textFrame("抱歉，AI 服务暂时不可用，请检查模型配置或稍后重试。")));

        return textFrames
                .concatWith(Flux.defer(() -> {
                    List<String> frames = new ArrayList<>(3);
                    RecordVO created = tools.getCreatedRecord();
                    if (created == null && !tools.isVaultUpdated()
                            && shouldFallbackRecord(request.getMessage(), replyBuffer.toString())) {
                        try {
                            created = aiQuickRecordService.saveFromChatFallback(
                                    userId, request.getMessage(), replyBuffer.toString());
                            if (created != null) {
                                log.info("AI chat tool-call fallback persisted recordId={} for userId={}",
                                        created.getId(), userId);
                            }
                        } catch (Exception e) {
                            log.warn("AI chat fallback record save failed, userId={}: {}", userId, e.getMessage());
                        }
                    }

                    if (created != null) {
                        frames.add(recordCreatedFrame(created));
                        frames.add(actionRefreshFrame("RECORD_CREATED"));
                    } else if (tools.isRecordCreated()) {
                        frames.add(actionRefreshFrame("RECORD_CREATED"));
                    }
                    if (tools.isVaultUpdated()) {
                        frames.add(actionRefreshFrame("VAULT_UPDATED"));
                    }
                    return Flux.fromIterable(frames);
                }))
                .concatWithValues("[DONE]");
    }

    private boolean shouldFallbackRecord(String userMessage, String assistantReply) {
        if (userMessage == null || userMessage.isBlank() || assistantReply == null || assistantReply.isBlank()) {
            return false;
        }
        String userText = userMessage.trim();
        if (!HAS_AMOUNT_PATTERN.matcher(userText).find()) {
            return false;
        }
        for (String kw : VAULT_OR_QUERY_KEYWORDS) {
            if (userText.contains(kw)) {
                return false;
            }
        }
        for (String confirm : REPLY_CONFIRM_KEYWORDS) {
            if (assistantReply.contains(confirm)) {
                return true;
            }
        }
        return false;
    }

    private String textFrame(String content) {
        return toJson(Map.of("type", "text", "content", content));
    }

    private String actionRefreshFrame(String content) {
        return toJson(Map.of("type", "action_refresh", "content", content));
    }

    private String recordCreatedFrame(RecordVO record) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "record_created");
        payload.put("record", record);
        return toJson(payload);
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Serialize SSE frame failed", e);
        }
    }
}
