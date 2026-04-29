package com.demo.daniel.service;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 极简 Redis 聊天记忆存储（仅支持 USER / AI / SYSTEM）
 * 使用 record，不可变，纯字符串存取，零序列化问题
 */
public record RedisChatMemoryStore(
        RedisTemplate<String, String> redisTemplate,
        String memoryId
) implements ChatMemoryStore {

    private static final String KEY_PREFIX = "chat:memory:";

    // 构造器校验
    public RedisChatMemoryStore {
        if (memoryId == null || memoryId.trim().isEmpty()) {
            throw new IllegalArgumentException("memoryId 不能为空");
        }
        if (redisTemplate == null) {
            throw new IllegalArgumentException("redisTemplate 不能为空");
        }
    }

    private static ChatMessage parse(String raw) {
        if (raw == null || !raw.contains(":")) return null;

        int colonIndex = raw.indexOf(':');
        String type = raw.substring(0, colonIndex);
        String text = raw.substring(colonIndex + 1);

        return switch (type) {
            case "USER" -> UserMessage.from(text);
            case "AI" -> AiMessage.from(text);
            case "SYSTEM" -> SystemMessage.from(text);
            default -> null; // 忽略未知类型
        };
    }

    private static String serialize(ChatMessage msg) {
        if (msg instanceof UserMessage userMsg) {
            return "USER:" + userMsg.singleText();
        }
        if (msg instanceof AiMessage aiMsg) {
            return "AI:" + aiMsg.text();
        }
        if (msg instanceof SystemMessage sysMsg) {
            return "SYSTEM:" + sysMsg.text();
        }
        return null; // 忽略其他类型
    }

    private String key() {
        return KEY_PREFIX + memoryId;
    }

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        List<String> rawList = redisTemplate.opsForList().range(key(), 0, -1);
        if (rawList == null || rawList.isEmpty()) {
            return List.of();
        }

        List<ChatMessage> messages = new ArrayList<>(rawList.size());
        for (String item : rawList) {
            ChatMessage msg = parse(item);
            if (msg != null) {
                messages.add(msg);
            }
        }
        return messages;
    }

    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        redisTemplate.delete(key());

        if (messages == null || messages.isEmpty()) {
            return;
        }

        List<String> rawList = new ArrayList<>(messages.size());
        for (ChatMessage msg : messages) {
            String raw = serialize(msg);
            if (raw != null) {
                rawList.add(raw);
            }
        }

        if (!rawList.isEmpty()) {
            redisTemplate.opsForList().rightPushAll(key(), rawList);
            redisTemplate.expire(key(), 7, TimeUnit.DAYS);
        }
    }

    @Override
    public void deleteMessages(Object memoryId) {
        redisTemplate.delete(key());
    }
}
