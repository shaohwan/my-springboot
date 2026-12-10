package com.demo.daniel.service;

import com.demo.daniel.properties.AgentScopeProperties;
import com.demo.daniel.util.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class WebSearchService {

    private static final int MAX_SNIPPET = 900;

    private static final int MAX_MERGED = 15;

    /**
     * 匹配英文实体名,如 Spring Boot、GPT-4.1
     */
    private static final Pattern ASCII_ENTITY = Pattern.compile("[A-Za-z][A-Za-z0-9.+#\\-]*(?:[ ]+[A-Za-z][A-Za-z0-9.+#\\-]*)*");

    private static final Pattern ISO_DATE = Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})");

    /**
     * 匹配中文日期(年份可省略)
     */
    private static final Pattern CN_DATE = Pattern.compile("(?:(\\d{4})\\s*年)?\\s*(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]");

    private static final Map<String, Integer> RELATIVE_DAYS = Map.of(
            "今天", 0, "今日", 0, "当天", 0,
            "昨天", -1, "昨日", -1, "前天", -2,
            "明天", 1, "明日", 1, "后天", 2);

    /**
     * 用法/集成/排错类问题的特征词(这类要搜官方文档,不是 latest release)
     */
    private static final Set<String> USAGE_HINTS = Set.of(
            "集成", "整合", "接入", "对接", "怎么", "如何", "用法", "使用", "教程", "示例", "例子",
            "配置", "依赖", "报错", "异常", "错误", "解决", "部署", "安装", "搭建", "入门", "指南",
            "how", "integrate", "integration", "setup", "config", "configuration", "example",
            "tutorial", "error", "exception", "starter");

    /**
     * 判定英文实体时忽略的口语词,避免闲聊也联网
     */
    private static final Set<String> ENTITY_STOPWORDS = Set.of(
            "the", "and", "for", "how", "what", "why", "when", "where", "who", "which",
            "is", "are", "was", "were", "can", "could", "should", "would", "will",
            "you", "your", "this", "that", "with", "from", "have", "has", "not",
            "please", "help", "hello", "thanks", "thank", "yes", "ok", "okay", "test", "demo");

    /**
     * 重试无意义的错误码:1113 余额不足、1110/1111/1112 账户类错误
     */
    private static final Set<String> FATAL_CODES = Set.of("1113", "1110", "1111", "1112");

    /**
     * 熔断时长:期间不再调检索,直接告知用户
     */
    private static final long CIRCUIT_BREAK_MS = 5 * 60 * 1000L;

    /**
     * 熔断截止时间(epoch millis);0 表示未熔断
     */
    private volatile long searchDisabledUntil = 0L;

    private volatile String lastSearchError = "";

    @Autowired
    private AgentScopeProperties properties;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public boolean shouldSearch(String question) {
        AgentScopeProperties.Model model = properties.getModel();
        if (!model.isForcedSearch() || StringUtils.isBlank(question)) {
            return false;
        }
        List<String> keywords = model.getSearchTriggerKeywords();
        if (keywords == null || keywords.isEmpty()) {
            return true;
        }
        if (hitsKeyword(question, keywords)) {
            return true;
        }
        return model.isSearchEntityTrigger() && hasTechEntity(question);
    }

    private static boolean hitsKeyword(String question, List<String> keywords) {
        if (StringUtils.isBlank(question) || keywords == null || keywords.isEmpty()) {
            return false;
        }
        String lower = question.toLowerCase(Locale.ROOT);
        return keywords.stream().anyMatch(k -> StringUtils.isNotBlank(k) && lower.contains(k.toLowerCase(Locale.ROOT)));
    }

    private static boolean hasTechEntity(String question) {
        Matcher matcher = ASCII_ENTITY.matcher(question);
        while (matcher.find()) {
            for (String word : matcher.group().split("\\s+")) {
                if (word.length() >= 3 && !ENTITY_STOPWORDS.contains(word.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    public SearchBundle retrieve(String question) {
        AgentScopeProperties.Model model = properties.getModel();
        String apiKey = model.getApiKey();
        if (StringUtils.isBlank(apiKey)) {
            log.warn("未配置 api-key,跳过强制联网检索");
            return new SearchBundle("", "", "未配置 api-key");
        }
        // 熔断期内直接返回
        if (System.currentTimeMillis() < searchDisabledUntil) {
            log.warn("联网检索处于熔断期,跳过本次检索: {}", lastSearchError);
            return new SearchBundle("", "", lastSearchError);
        }
        String year = String.valueOf(LocalDate.now().getYear());
        String recency = resolveRecency(question);
        // 整句自然语言召回很差,先让模型改写成关键词查询
        List<String> queries = rewriteQueries(question, year);
        if (queries.isEmpty()) {
            queries = fallbackQueries(question, year);
            log.info("查询改写不可用,回退查询: {}", queries);
        }
        log.info("强制联网检索: recency={}, queries={}", recency.isEmpty() ? "不限制" : recency, queries);
        Map<String, JsonNode> merged = new LinkedHashMap<>();
        List<String> failures = new ArrayList<>();
        for (String query : queries) {
            for (JsonNode item : searchOnce(query, recency, failures)) {
                String link = text(item, "link");
                String key = link.isEmpty() ? text(item, "title") : link;
                if (!key.isEmpty()) {
                    merged.putIfAbsent(key, item);
                }
            }
        }
        // 必须按发布日期倒序,否则模型会照着排在前面的老页面答
        List<JsonNode> items = new ArrayList<>(merged.values());
        items.sort(BY_DATE_DESC);
        String newest = items.isEmpty() ? "" : dateKey(items.get(0));
        if (items.isEmpty()) {
            // 没搜到时把原因带出去,否则模型只会含糊地说"没检索到"
            String reason = failures.isEmpty() ? "未检索到任何结果" : String.join("; ", new LinkedHashSet<>(failures));
            return new SearchBundle("", "", reason);
        }
        return new SearchBundle(format(items, newest), "0000-00-00".equals(newest) ? "" : newest, "");
    }

    /**
     * 检索结果:资料文本 + 最新发布日期 + 失败原因(成功为空串)
     */
    public record SearchBundle(String refs, String newestDate, String error) {
    }

    /**
     * 按发布日期倒序,无日期的排最后
     */
    private static final Comparator<JsonNode> BY_DATE_DESC =
            (a, b) -> dateKey(b).compareTo(dateKey(a));

    /**
     * 取 yyyy-MM-dd 前缀,字典序即时间序
     */
    private static String dateKey(JsonNode node) {
        String date = text(node, "publish_date");
        return date.length() >= 10 ? date.substring(0, 10) : "0000-00-00";
    }

    private List<String> rewriteQueries(String question, String year) {
        AgentScopeProperties.Model model = properties.getModel();
        String prompt = "把下面的问题改写成 2 条适合搜索引擎的关键词查询,用于查找最新信息。"
                + "要求:保留核心实体名;软件/框架/云产品/API 这类技术实体一律用英文原名(例如 Spring Boot、OutboundBot),"
                + "查询词整体优先用英文,因为实测中文泛问只能召回多年前的老页面;"
                + "加上 latest、release、version 等时效词与年份 " + year + ";"
                + "但如果问题是问怎么集成、怎么用、怎么配置或报错怎么解决,就不要加 latest/release/version,"
                + "改用 integration、tutorial、example、configuration、troubleshooting 这类词去找官方文档与示例;"
                + "如果问题里有\"今天/昨天/明天\"这类相对时间,先换算成具体日期(yyyy-MM-dd)写进查询,不要保留相对词;"
                + "如果问题里已经写明了具体日期,保留问题里的日期,不要替换成别的年份;"
                + "两条查询要有互补性(一条偏官方发布说明,一条偏最新动态);"
                + "每行一条,只输出查询词本身,不要序号、引号、解释或标点。\n问题:" + question;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model.getModelName());
        body.put("stream", false);
        body.put("max_tokens", 800);
        body.put("temperature", 0.2);
        body.put("messages", List.of(Map.of("role", "user", "content", prompt)));
        try {
            HttpResponse<String> response = postJson("/chat/completions", body, 10);
            if (response.statusCode() != 200) {
                log.warn("查询改写返回非 200: status={}", response.statusCode());
                return List.of();
            }
            JsonNode root = JsonUtils.parse(response.body());
            JsonNode message = root == null ? null : root.path("choices").path(0).path("message");
            String content = message == null ? "" : message.path("content").asText("");
            if (content.isBlank() && message != null) {
                // 推理模型可能把额度全花在思考链上,正文为空时退而取思考内容
                content = message.path("reasoning_content").asText("");
            }
            List<String> queries = new ArrayList<>();
            for (String line : content.split("\\r?\\n")) {
                String q = line.replaceAll("^[\\s\\d.、\\-*\"'`]+", "").replaceAll("[\"'`]+$", "").trim();
                if (!q.isEmpty() && queries.size() < 2) {
                    queries.add(q);
                }
            }
            if (!queries.isEmpty()) {
                log.info("查询改写: [{}] -> {}", question, queries);
            }
            return queries;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (Exception e) {
            log.warn("查询改写失败,回退到通用查询: {}", e.getMessage());
            return List.of();
        }
    }

    private String resolveRecency(String question) {
        AgentScopeProperties.Model model = properties.getModel();
        String askedDate = extractAskedDate(question);
        boolean news = hitsKeyword(question, model.getSearchNewsKeywords());
        String newsRecency = StringUtils.isNotBlank(model.getSearchNewsRecencyFilter())
                ? model.getSearchNewsRecencyFilter()
                : model.getSearchRecencyFilter();
        if (askedDate != null) {
            // 问的是近几天的具体日期仍可限定近期,问历史日期则不能限
            long days = ChronoUnit.DAYS.between(LocalDate.parse(askedDate), LocalDate.now());
            return news && days >= 0 && days <= 7 ? newsRecency : "";
        }
        return news ? newsRecency : model.getSearchRecencyFilter();
    }

    public static String extractAskedDate(String question) {
        if (question == null) {
            return null;
        }
        for (Map.Entry<String, Integer> relative : RELATIVE_DAYS.entrySet()) {
            if (question.contains(relative.getKey())) {
                return LocalDate.now().plusDays(relative.getValue()).toString();
            }
        }
        Matcher iso = ISO_DATE.matcher(question);
        if (iso.find()) {
            return String.format("%s-%02d-%02d", iso.group(1),
                    Integer.parseInt(iso.group(2)), Integer.parseInt(iso.group(3)));
        }
        Matcher cn = CN_DATE.matcher(question);
        if (cn.find()) {
            String year = cn.group(1) != null ? cn.group(1) : String.valueOf(LocalDate.now().getYear());
            return String.format("%s-%02d-%02d", year,
                    Integer.parseInt(cn.group(2)), Integer.parseInt(cn.group(3)));
        }
        return null;
    }

    private List<String> fallbackQueries(String question, String year) {
        String entity = extractAsciiEntity(question);
        String askedDate = extractAskedDate(question);
        String q = question.trim();
        // 问题里已含该实体就不再重复拼,否则会丢掉中文实体
        String tail = entity.isEmpty() || q.toLowerCase(Locale.ROOT).contains(entity.toLowerCase(Locale.ROOT))
                ? ""
                : " " + entity;
        if (askedDate != null) {
            // 指定日期必须带进查询,否则全是旧报道
            String second = entity.isEmpty() ? askedDate + " 新闻 时事" : entity + " " + askedDate;
            return List.of(q + " " + askedDate, second);
        }
        if (isUsageQuestion(question)) {
            // 问用法:要官方文档与示例,不能搜 latest release
            return List.of(q + tail + " integration tutorial example",
                    q + tail + " official documentation configuration");
        }
        // 三条互补:版本号 / 发布说明 / 中文动态
        return List.of(q + tail + " latest release version " + year,
                q + tail + " release notes " + year,
                q + " " + year + " 更新 发布");
    }

    private static boolean isUsageQuestion(String question) {
        String lower = question.toLowerCase(Locale.ROOT);
        return USAGE_HINTS.stream().anyMatch(lower::contains);
    }

    private static String extractAsciiEntity(String question) {
        Matcher matcher = ASCII_ENTITY.matcher(question);
        List<String> words = new ArrayList<>();
        while (matcher.find() && words.size() < 4) {
            words.add(matcher.group());
        }
        return String.join(" ", words);
    }

    private List<JsonNode> searchOnce(String query, String recency, List<String> failures) {
        AgentScopeProperties.Model model = properties.getModel();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("search_engine", StringUtils.isNotBlank(model.getSearchEngine()) ? model.getSearchEngine() : "search_pro");
        body.put("search_query", query);
        if (model.getSearchCount() != null) {
            body.put("count", model.getSearchCount());
        }
        if (StringUtils.isNotBlank(model.getSearchContentSize())) {
            body.put("content_size", model.getSearchContentSize());
        }
        // 时间范围由调用方决定
        if (StringUtils.isNotBlank(recency)) {
            body.put("search_recency_filter", recency);
        }
        if (StringUtils.isNotBlank(model.getSearchDomainFilter())) {
            body.put("search_domain_filter", model.getSearchDomainFilter());
        }
        try {
            HttpResponse<String> response = postJson("/web_search", body, 30);
            if (response.statusCode() != 200) {
                String reason = errorReason(response);
                failures.add(reason);
                log.warn("强制联网检索返回非 200: query={}, status={}, body={}", query, response.statusCode(), brief(response.body()));
                if (isFatal(response)) {
                    tripCircuit(reason);
                }
                return List.of();
            }
            JsonNode root = JsonUtils.parse(response.body());
            if (root == null) {
                return List.of();
            }
            JsonNode results = root.path("search_result");
            if (!results.isArray()) {
                return List.of();
            }
            List<JsonNode> list = new ArrayList<>();
            results.forEach(list::add);
            return list;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            failures.add("检索被中断");
            log.warn("强制联网检索被中断: query={}", query);
            return List.of();
        } catch (Exception e) {
            failures.add("检索请求异常: " + e.getMessage());
            log.warn("强制联网检索失败(不影响对话,模型将按无参考资料处理): query={}, {}", query, e.getMessage());
            return List.of();
        }
    }

    private static String errorReason(HttpResponse<String> response) {
        String body = response.body();
        if (StringUtils.isNotBlank(body)) {
            try {
                JsonNode root = JsonUtils.parse(body);
                if (root != null) {
                    String message = root.path("error").path("message").asText("");
                    String code = root.path("error").path("code").asText("");
                    if (!message.isBlank()) {
                        return code.isBlank() ? message : message + "(错误码 " + code + ")";
                    }
                }
            } catch (Exception ignored) {
                // 响应不是 JSON,退回状态码
            }
        }
        return "HTTP " + response.statusCode();
    }

    private void tripCircuit(String reason) {
        lastSearchError = reason;
        searchDisabledUntil = System.currentTimeMillis() + CIRCUIT_BREAK_MS;
        log.error("联网检索不可用,熔断 {} 分钟: {}", CIRCUIT_BREAK_MS / 60000, reason);
    }

    /**
     * 把检索结果渲染成编号参考资料块(日期与来源仅供模型判断时效)
     */
    private String format(List<JsonNode> items, String newestDate) {
        if (items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("以下资料已按发布日期从新到旧排序,排在最前面的是最新的;其中最新的【资料发布日期】是 ")
                .append(newestDate).append("。\n");
        sb.append("重要:每条标注的日期是该网页的【资料发布日期】,不等于事件发生时间,不要把它当成事件发生的时间。\n\n");
        Set<String> used = new LinkedHashSet<>();
        int idx = 0;
        for (JsonNode item : items) {
            if (idx >= MAX_MERGED) {
                break;
            }
            String title = text(item, "title");
            String content = text(item, "content");
            if (content.isEmpty() && title.isEmpty()) {
                continue;
            }
            idx++;
            used.add(title);
            sb.append('[').append(idx).append("] ");
            String date = text(item, "publish_date");
            if (!date.isEmpty()) {
                sb.append("资料发布日期:").append(date).append(' ');
            }
            String media = text(item, "media");
            if (!media.isEmpty()) {
                sb.append("来源:").append(media).append(' ');
            }
            String link = text(item, "link");
            if (!link.isEmpty()) {
                sb.append(link).append('\n');
            }
            if (!title.isEmpty()) {
                sb.append("标题:").append(title).append('\n');
            }
            if (!content.isEmpty()) {
                sb.append("摘要:").append(brief(content)).append('\n');
            }
            sb.append('\n');
        }
        String refs = sb.toString().trim();
        if (!refs.isEmpty()) {
            log.info("强制联网检索合并后注入 {} 条参考资料,最新三条: {}", idx, topBrief(items));
        }
        return refs;
    }

    private String topBrief(List<JsonNode> items) {
        List<String> tops = new ArrayList<>();
        for (JsonNode item : items) {
            if (tops.size() >= 3) {
                break;
            }
            String title = text(item, "title");
            if (title.isEmpty() && text(item, "content").isEmpty()) {
                continue;
            }
            String date = text(item, "publish_date");
            tops.add((date.isEmpty() ? "无日期" : date) + " | " + (title.length() > 40 ? title.substring(0, 40) + "…" : title));
        }
        return String.join(" ;; ", tops);
    }

    private HttpResponse<String> postJson(String path, Map<String, Object> body, int timeoutSeconds) throws Exception {
        AgentScopeProperties.Model model = properties.getModel();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(trimSlash(model.getBaseUrl()) + path))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Authorization", "Bearer " + model.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJson(body), StandardCharsets.UTF_8))
                .build();
        return sendWithRetry(request);
    }

    /**
     * 遇到 429 或 5xx 时退避重试
     */
    private HttpResponse<String> sendWithRetry(HttpRequest request) throws Exception {
        long backoff = 800L;
        HttpResponse<String> response = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (isFatal(response)) {
                // 余额不足等账户错误:退避重试不会变好
                return response;
            }
            if (response.statusCode() != 429 && response.statusCode() < 500) {
                return response;
            }
            log.warn("接口限流或繁忙: status={}, 第 {} 次退避重试", response.statusCode(), attempt + 1);
            Thread.sleep(backoff);
            backoff *= 2;
        }
        return response;
    }

    private static boolean isFatal(HttpResponse<String> response) {
        String body = response.body();
        if (StringUtils.isEmpty(body)) {
            return false;
        }
        return FATAL_CODES.stream().anyMatch(code -> body.contains("\"code\":\"" + code + "\""));
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.path(field);
        return v.isMissingNode() || v.isNull() ? "" : v.asText("").trim();
    }

    private static String brief(String s) {
        String t = s.trim();
        return t.length() <= MAX_SNIPPET ? t : t.substring(0, MAX_SNIPPET) + "…";
    }

    private static String trimSlash(String baseUrl) {
        String u = baseUrl == null ? "" : baseUrl.trim();
        return u.endsWith("/") ? u.substring(0, u.length() - 1) : u;
    }
}
