package com.demo.daniel.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConfigurationProperties(prefix = "agentscope")
@Data
public class AgentScopeProperties {

    private Model model = new Model();

    private Agent agent = new Agent();

    private Memory memory = new Memory();

    @Data
    public static class Model {

        private String apiKey;

        private String baseUrl = "https://open.bigmodel.cn/api/paas/v4";

        private String modelName = "glm-4.5-flash";

        /**
         * 报文格式化器:glm / openai / deepseek / kimi
         */
        private String formatter = "glm";

        private boolean stream = true;

        private Double temperature = 0.7;

        private Integer maxTokens = 4096;

        /**
         * GLM 思考模式:enabled / disabled,留空不发送该参数(glm-4.5-flash 不支持)
         */
        private String thinking = "";

        /**
         * 是否开启智谱服务端联网搜索(web_search 工具,模型自决,实测不可靠)
         */
        private boolean searchEnabled = false;

        /**
         * 检索引擎:search_std / search_pro / search_pro_sogou / search_pro_quark,留空用服务端默认
         */
        private String searchEngine = "search_pro";

        /**
         * 返回给模型的检索结果条数,范围 1-50
         */
        private Integer searchCount = 10;

        /**
         * 网页摘要字数档位:low / medium / high
         */
        private String searchContentSize = "high";

        /**
         * 只检索指定域名,逗号分隔;默认留空(钉死域名会搜死其它厂商的提问)
         */
        private String searchDomainFilter = "";

        /**
         * 检索结果使用提示,须含 {search_result} 占位符;{today} 运行时替换为当天日期
         */
        private String searchPrompt = "";

        /**
         * 两步强制联网检索:后端先无条件调 Web Search 拿带日期的结果,再注入给模型作答
         */
        private boolean forcedSearch = false;

        /**
         * 检索结果时间范围:day/week/month/year/noLimit,留空不限制(版本类问题必须留空)
         */
        private String searchRecencyFilter = "";

        /**
         * 新闻类问题改用的时间范围,留空回退到 searchRecencyFilter
         */
        private String searchNewsRecencyFilter = "";

        /**
         * 命中任一即判为新闻类问题;不要放"最新/最近/今天"这类词
         */
        private List<String> searchNewsKeywords = List.of();

        /**
         * 命中任一关键词才触发强制检索,留空则每条非续写消息都检索
         */
        private List<String> searchTriggerKeywords = List.of();

        /**
         * 关键词表没覆盖到时,问题里出现英文技术实体(长度 ≥ 3)也触发检索
         */
        private boolean searchEntityTrigger = false;
    }

    @Data
    public static class Agent {

        /**
         * Agent 名称
         */
        private String name = "assistant";

        private String systemPrompt = "你是 my-springboot 平台的智能助手,用简洁、友好的中文回答问题。";

        private int triggerMessages = 30;

        private int keepMessages = 10;

        private String workspace = ".agentscope/workspace";
    }

    @Data
    public static class Memory {

        private String keyPrefix = "myapp:session:";

        private String stateKey = "agent_state";
    }
}
