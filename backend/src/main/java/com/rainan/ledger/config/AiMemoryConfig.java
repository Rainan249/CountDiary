package com.rainan.ledger.config;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.Assert;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Configuration
public class AiMemoryConfig {

    private static final int MAX_CONVERSATIONS = 500;
    private static final Duration IDLE_TTL = Duration.ofHours(24);

    @Bean
    public BoundedChatMemoryRepository chatMemoryRepository() {
        return new BoundedChatMemoryRepository(MAX_CONVERSATIONS, IDLE_TTL);
    }

    /**
     * 进程内多轮记忆，按 conversationId 隔离；每个会话保留最近 20 条消息，
     * 底层仓库限制最多 500 个会话并按 LRU + 24 小时空闲过期淘汰，避免 OOM。
     */
    @Bean
    public ChatMemory chatMemory(BoundedChatMemoryRepository chatMemoryRepository) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(20)
                .build();
    }

    /**
     * 线程安全的有界内存会话仓库：支持 LRU 容量上限与空闲 TTL 过期。
     */
    public static class BoundedChatMemoryRepository implements ChatMemoryRepository {

        private final int maxConversations;
        private final long ttlMillis;
        private final LinkedHashMap<String, MemoryEntry> store;

        public BoundedChatMemoryRepository(int maxConversations, Duration ttl) {
            Assert.isTrue(maxConversations > 0, "maxConversations must be positive");
            Assert.notNull(ttl, "ttl must not be null");
            Assert.isTrue(!ttl.isNegative() && !ttl.isZero(), "ttl must be positive");
            this.maxConversations = maxConversations;
            this.ttlMillis = ttl.toMillis();
            this.store = new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, MemoryEntry> eldest) {
                    return size() > BoundedChatMemoryRepository.this.maxConversations;
                }
            };
        }

        @Override
        public synchronized List<String> findConversationIds() {
            purgeExpiredLocked(System.currentTimeMillis());
            return new ArrayList<>(store.keySet());
        }

        @Override
        public synchronized List<Message> findByConversationId(String conversationId) {
            Assert.hasText(conversationId, "conversationId cannot be null or empty");
            long now = System.currentTimeMillis();
            MemoryEntry entry = store.get(conversationId);
            if (entry == null) {
                return List.of();
            }
            if (isExpired(entry, now)) {
                store.remove(conversationId);
                return List.of();
            }
            entry.lastAccessMillis = now;
            return new ArrayList<>(entry.messages);
        }

        @Override
        public synchronized void saveAll(String conversationId, List<Message> messages) {
            Assert.hasText(conversationId, "conversationId cannot be null or empty");
            Assert.notNull(messages, "messages cannot be null");
            Assert.noNullElements(messages, "messages cannot contain null elements");
            long now = System.currentTimeMillis();
            purgeExpiredLocked(now);
            store.put(conversationId, new MemoryEntry(new ArrayList<>(messages), now));
        }

        @Override
        public synchronized void deleteByConversationId(String conversationId) {
            Assert.hasText(conversationId, "conversationId cannot be null or empty");
            store.remove(conversationId);
        }

        /**
         * 清理指定用户的全部会话记忆（键前缀为 "{userId}:"）。
         */
        public synchronized void evictByUserId(Long userId) {
            if (userId == null) {
                return;
            }
            String prefix = userId + ":";
            store.keySet().removeIf(key -> key.startsWith(prefix));
        }

        private boolean isExpired(MemoryEntry entry, long now) {
            return now - entry.lastAccessMillis > ttlMillis;
        }

        private void purgeExpiredLocked(long now) {
            Iterator<Map.Entry<String, MemoryEntry>> iterator = store.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<String, MemoryEntry> next = iterator.next();
                if (isExpired(next.getValue(), now)) {
                    iterator.remove();
                } else {
                    break;
                }
            }
        }

        private static final class MemoryEntry {
            private final List<Message> messages;
            private long lastAccessMillis;

            private MemoryEntry(List<Message> messages, long lastAccessMillis) {
                this.messages = messages;
                this.lastAccessMillis = lastAccessMillis;
            }
        }
    }
}
