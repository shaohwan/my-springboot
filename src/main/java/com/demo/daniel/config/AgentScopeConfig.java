package com.demo.daniel.config;

import com.demo.daniel.properties.AgentScopeProperties;
import io.agentscope.core.formatter.Formatter;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.state.AgentStateStore;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.compat.deepseek.DeepSeekFormatter;
import io.agentscope.extensions.model.openai.compat.glm.GLMFormatter;
import io.agentscope.extensions.model.openai.compat.kimi.KimiFormatter;
import io.agentscope.extensions.model.openai.dto.OpenAIMessage;
import io.agentscope.extensions.model.openai.dto.OpenAIRequest;
import io.agentscope.extensions.model.openai.dto.OpenAIResponse;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;
import io.agentscope.extensions.redis.state.RedisAgentStateStore;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Configuration
@Slf4j
public class AgentScopeConfig {

    private static final String DEFAULT_SEARCH_PROMPT =
            "请优先依据网络搜索到的 {search_result} 作答,不要凭记忆编造。"
                    + "涉及某厂商产品的 API/版本/参数时,只采信其官方文档域名的结果,忽略第三方教程与聚合站。"
                    + "若参考信息中存在多个版本号或相互冲突的内容,选取发布时间最新的那条作为主要答案,其余说明为历史版本。"
                    + "今天的日期是{today}。";

    private static final DateTimeFormatter CHINESE_DATE = DateTimeFormatter.ofPattern("yyyy年M月d日");

    private static Formatter<OpenAIMessage, OpenAIResponse, OpenAIRequest> resolveFormatter(String name) {
        String key = name == null ? "glm" : name.trim().toLowerCase();
        return switch (key) {
            case "openai" -> new OpenAIChatFormatter();
            case "deepseek" -> new DeepSeekFormatter();
            case "kimi" -> new KimiFormatter();
            default -> new GLMFormatter();
        };
    }

    @Bean
    public Model chatModel(AgentScopeProperties properties) {
        AgentScopeProperties.Model model = properties.getModel();
        if (StringUtils.isBlank(model.getApiKey())) {
            // 漏配 Key 时先提示,避免只能看到模型的鉴权报错
            log.warn("未配置 agentscope.model.api-key(可通过环境变量 GLM_API_KEY 注入),AI 对话将无法调用模型");
        }
        GenerateOptions.Builder optionsBuilder = GenerateOptions.builder()
                .temperature(model.getTemperature())
                .maxTokens(model.getMaxTokens());
        // thinking 仅部分模型支持(glm-4.5-flash 不支持),留空不发送
        String thinking = model.getThinking();
        if (StringUtils.isNotBlank(thinking)) {
            optionsBuilder.additionalBodyParam("thinking", Map.of("type", thinking));
        }
        // 智谱服务端联网搜索:由 GLM 服务端自己检索并作答,默认关闭
        if (model.isSearchEnabled()) {
            Map<String, Object> webSearch = new LinkedHashMap<>();
            webSearch.put("enable", true);
            webSearch.put("search_result", true);
            if (StringUtils.isNotBlank(model.getSearchEngine())) {
                webSearch.put("search_engine", model.getSearchEngine());
            }
            if (model.getSearchCount() != null) {
                webSearch.put("count", model.getSearchCount());
            }
            if (StringUtils.isNotBlank(model.getSearchContentSize())) {
                webSearch.put("content_size", model.getSearchContentSize());
            }
            // 限定域名能防第三方教程冲淡,但会把其它厂商的提问一起搜死,默认留空
            if (StringUtils.isNotBlank(model.getSearchDomainFilter())) {
                webSearch.put("search_domain_filter", model.getSearchDomainFilter());
            }
            String searchPrompt = StringUtils.isNotBlank(model.getSearchPrompt()) ? model.getSearchPrompt() : DEFAULT_SEARCH_PROMPT;
            // 不注入当天日期,模型会把训练截止时当成"现在"
            webSearch.put("search_prompt",
                    searchPrompt.replace("{today}", LocalDate.now().format(CHINESE_DATE)));
            optionsBuilder.additionalBodyParam("tools", List.of(Map.of("type", "web_search", "web_search", webSearch)));
            log.info("已开启智谱联网搜索(web_search): engine={}, count={}, contentSize={}",
                    model.getSearchEngine(), model.getSearchCount(), model.getSearchContentSize());
        }
        return OpenAIChatModel.builder()
                .apiKey(model.getApiKey())
                .baseUrl(model.getBaseUrl())
                .modelName(model.getModelName())
                .stream(model.isStream())
                .generateOptions(optionsBuilder.build())
                .formatter(resolveFormatter(model.getFormatter()))
                .build();
    }

    @Bean(destroyMethod = "shutdown")
    public RedisClient agentscopeRedisClient(RedisProperties redis) {
        RedisURI.Builder builder = RedisURI.builder()
                .withHost(redis.getHost())
                .withPort(redis.getPort())
                .withDatabase(redis.getDatabase());
        String password = redis.getPassword();
        if (StringUtils.isNotBlank(password)) {
            builder.withPassword(password.toCharArray());
        }
        log.info("AgentScope Redis 状态存储连接: {}:{}/{}", redis.getHost(), redis.getPort(), redis.getDatabase());
        return RedisClient.create(builder.build());
    }

    @Bean
    public AgentStateStore agentStateStore(RedisClient agentscopeRedisClient, AgentScopeProperties properties) {
        return RedisAgentStateStore.builder()
                .lettuceClient(agentscopeRedisClient)
                .keyPrefix(properties.getMemory().getKeyPrefix())
                .build();
    }

    @Bean
    public Supplier<HarnessAgent> assistantAgentFactory(AgentScopeProperties properties, Model chatModel, AgentStateStore agentStateStore) {
        AgentScopeProperties.Agent agent = properties.getAgent();
        // 每次请求新建实例:Agent 内部状态非线程安全,单例并发会串台;纯聊天,禁用文件/shell/web/子代理等全部工具
        return () -> HarnessAgent.builder()
                .name(agent.getName())
                // 每次请求拼上当天日期,否则"今天最新"会答成训练截止那年
                .sysPrompt(agent.getSystemPrompt() + "\n今天的日期是" + LocalDate.now().format(CHINESE_DATE) + "。")
                .model(chatModel)
                .stateStore(agentStateStore)
                .workspace(Paths.get(agent.getWorkspace()))
                .compaction(CompactionConfig.builder()
                        .triggerMessages(agent.getTriggerMessages())
                        .keepMessages(agent.getKeepMessages())
                        .build())
                .disableFilesystemTools()
                .disableShellTool()
                .disableWebTools()
                .disableMemoryTools()
                .disableMemoryHooks()
                .disableTranscript()
                .disableDynamicSkills()
                .disableDefaultWorkspaceSkills()
                .disableDynamicSubagents()
                .disableSubagents()
                .disableToolsConfig()
                .disableAtPathExpansion()
                .disableWorkspaceContext()
                .build();
    }
}
