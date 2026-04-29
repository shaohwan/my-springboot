package com.demo.daniel.config;

import com.demo.daniel.service.RedisChatMemoryStore;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.RedisTemplate;

@Configuration
@Slf4j
public class AiConfig {

    @Bean
    public ChatMemoryProvider chatMemoryProvider(RedisTemplate<String, String> redisTemplate) {
        return memoryIdObj -> {
            String memoryId = memoryIdObj.toString();
            if (memoryId == null || memoryId.isBlank()) {
                throw new IllegalArgumentException("memoryId 不能为空");
            }
            ChatMemoryStore store = new RedisChatMemoryStore(redisTemplate, memoryId);
            return MessageWindowChatMemory.builder()
                    .maxMessages(50)
                    .chatMemoryStore(store)
                    .build();
        };
    }
}
