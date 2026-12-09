package com.rainan.ledger.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rainan.ledger.ai.DynamicChatClientFactory;
import com.rainan.ledger.ai.LedgerAiTools;
import com.rainan.ledger.dto.ChatRequest;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatService {

    private final DynamicChatClientFactory chatClientFactory;
    private final ChatMemory chatMemory;
    private final BizRecordMapper recordMapper;
    private final BizCategoryMapper categoryMapper;
    private final BudgetService budgetService;
    private final VaultService vaultService;
    private final UserActivityService userActivityService;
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

        Flux<String> textFrames = chatClient.prompt()
                .user(request.getMessage())
                .tools(tools)
                .advisors(spec -> spec.advisors(memoryAdvisor)
                        .param(ChatMemory.CONVERSATION_ID, memoryConversationId))
                .stream()
                .content()
                .map(this::textFrame)
                .doOnError(error -> log.error("AI chat stream failed, userId={}", userId, error))
                .onErrorResume(error -> Flux.just(textFrame("抱歉，AI 服务暂时不可用，请检查模型配置或稍后重试。")));

        return textFrames
                .concatWith(Flux.defer(() -> {
                    List<String> frames = new ArrayList<>(2);
                    if (tools.isRecordCreated()) {
                        frames.add(actionRefreshFrame("RECORD_CREATED"));
                    }
                    if (tools.isVaultUpdated()) {
                        frames.add(actionRefreshFrame("VAULT_UPDATED"));
                    }
                    return Flux.fromIterable(frames);
                }))
                .concatWithValues("[DONE]");
    }

    private String textFrame(String content) {
        return toJson(Map.of("type", "text", "content", content));
    }

    private String actionRefreshFrame(String content) {
        return toJson(Map.of("type", "action_refresh", "content", content));
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Serialize SSE frame failed", e);
        }
    }
}
