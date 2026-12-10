package com.demo.daniel.service;

import com.demo.daniel.exception.BusinessException;
import com.demo.daniel.model.vo.ChatMessageVO;
import com.demo.daniel.properties.AgentScopeProperties;
import io.agentscope.core.agent.AgentRun;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.TextBlockDeltaEvent;
import io.agentscope.core.message.AssistantMessage;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.state.AgentState;
import io.agentscope.core.state.AgentStateStore;
import io.agentscope.harness.agent.HarnessAgent;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.Supplier;

@Slf4j
@Service
public class AssistantService {

    private static final String INTERRUPTED_MARK =
            "\n\n（该回答因用户点击停止生成而中断,内容尚未完成;若用户要求继续,请从中断处接着往下写,不要重复上面已输出的内容）";

    private static final int ANCHOR_CHARS = 300;

    private static final Set<String> CONTINUE_INTENTS = Set.of(
            "继续", "继续写", "继续说", "继续输出", "接着", "接着写", "接着说", "往下写", "continue", "go on", "keep going");

    private static final DateTimeFormatter CHINESE_DATE = DateTimeFormatter.ofPattern("yyyy年M月d日");

    /**
     * 注入资料块开头,用于从历史里识别并剥离
     */
    private static final String REF_BLOCK_MARK = "【系统已为你联网检索到以下参考资料";

    private static final String USER_QUESTION_MARK = "\n\n【用户问题】\n";

    @Autowired
    private Supplier<HarnessAgent> agentFactory;
    @Autowired
    private AgentStateStore stateStore;
    @Autowired
    private AgentScopeProperties properties;
    @Autowired
    private WebSearchService webSearchService;
    @Autowired
    private UserService userService;

    public Flux<String> chat(String username, String sessionId, String message) {
        String userId;
        try {
            userId = resolveUserId(username);
        } catch (BusinessException e) {
            // SSE 接口不能返回 JSON 错误体,否则前端解析不到任何分块
            log.warn("AI 对话失败,用户不存在: username={}", username);
            return Flux.just("错误:用户不存在");
        }
        // 落库走 CAS 会覆盖流结束的剥离,入口再清一次
        sanitizeHistory(userId, sessionId, null);
        RuntimeContext context = RuntimeContext.builder()
                .userId(userId)
                .sessionId(sessionId)
                .build();
        ContinueContext plan = resolveContinueIntent(userId, sessionId, message);
        // 先检索再注入(阻塞调用放弹性线程)
        return Mono.fromCallable(() -> enrichWithReferences(message, plan))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(augmented -> streamAnswer(augmented.message(), plan, context)
                        // 流结束时剥离;可能被落库覆盖,兜底在下一轮入口
                        .doOnComplete(() -> {
                            if (augmented.injected()) {
                                stripInjectedReferences(userId, sessionId, message);
                            }
                        }))
                .doOnError(e -> {
                    // 用户停止/切走导致的取消属于正常中止,不算故障
                    if (e instanceof CancellationException) {
                        log.info("本轮回答已取消: userId={}, sessionId={}", userId, sessionId);
                    } else {
                        log.error("AI 对话异常: userId={}, sessionId={}", userId, sessionId, e);
                    }
                })
                .onErrorResume(e -> e instanceof CancellationException ? Flux.empty() : Flux.just(friendlyError(e)));
    }

    /**
     * 流结束后剥离注入的资料;Agent 可能稍后才落库,故重试几次
     */
    private void stripInjectedReferences(String userId, String sessionId, String rawMessage) {
        for (int attempt = 0; attempt < 3; attempt++) {
            if (sanitizeHistory(userId, sessionId, rawMessage)) {
                return;
            }
            sleepQuietly();
        }
    }

    private boolean sanitizeHistory(String userId, String sessionId, String fallbackMessage) {
        AgentState state = loadState(userId, sessionId).orElse(null);
        if (state == null) {
            return false;
        }
        List<Msg> context = state.contextMutable();
        int cleaned = 0;
        int removed = 0;
        for (int i = 0; i < context.size(); i++) {
            Msg msg = context.get(i);
            if (msg.getRole() != MsgRole.USER) {
                continue;
            }
            String text = msg.getTextContent();
            if (!StringUtils.contains(text, REF_BLOCK_MARK)) {
                continue;
            }
            String original = originalQuestion(text);
            if (original == null) {
                if (StringUtils.isNotBlank(fallbackMessage)) {
                    original = fallbackMessage;
                } else {
                    log.warn("历史里的注入资料缺少问题分隔标记,跳过剥离: userId={}, sessionId={}", userId, sessionId);
                    continue;
                }
            }
            context.set(i, new UserMessage(original));
            cleaned++;
            removed += text.length() - original.length();
        }
        if (cleaned == 0) {
            return false;
        }
        saveState(userId, sessionId, state);
        log.info("已从会话历史剥离注入的检索资料: userId={}, sessionId={}, 消息数={}, 剥离字数={}",
                userId, sessionId, cleaned, removed);
        return true;
    }

    /**
     * 展示用:历史里残留的注入资料只显示用户原问题
     */
    private static String stripRefs(String text) {
        if (!StringUtils.contains(text, REF_BLOCK_MARK)) {
            return text;
        }
        String original = originalQuestion(text);
        return original == null ? "" : original;
    }

    /**
     * 取出注入块里的用户原问题;没有分隔标记返回 null
     */
    private static String originalQuestion(String text) {
        int idx = text.lastIndexOf(USER_QUESTION_MARK);
        return idx >= 0 ? text.substring(idx + USER_QUESTION_MARK.length()).trim() : null;
    }

    /**
     * 前端只存了用户名,会话状态一律按用户 id 隔离
     */
    private String resolveUserId(String username) {
        return String.valueOf(userService.getProfile(username).getId());
    }

    private Optional<AgentState> loadState(String userId, String sessionId) {
        return stateStore.get(userId, sessionId, properties.getMemory().getStateKey(), AgentState.class);
    }

    private void saveState(String userId, String sessionId, AgentState state) {
        stateStore.save(userId, sessionId, properties.getMemory().getStateKey(), state);
    }

    private static void sleepQuietly() {
        try {
            Thread.sleep(250L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String friendlyError(Throwable e) {
        String message = StringUtils.defaultString(e.getMessage());
        Throwable root = e;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        String rootMessage = StringUtils.defaultString(root.getMessage());
        String all = message + " " + rootMessage;
        if (all.contains("429") || all.contains("1305") || all.contains("Retries exhausted")
                || all.contains("RateLimit") || all.contains("访问量过大")) {
            return "\n[提示] 当前模型访问量过大,请稍后再试一次。";
        }
        if (all.contains("timeout") || all.contains("Timeout")) {
            return "\n[提示] 模型响应超时,请稍后再试一次。";
        }
        return "\n[提示] 本次回答生成失败,请稍后重试。";
    }

    private Augmented enrichWithReferences(String rawMessage, ContinueContext plan) {
        // 续写轮次不检索
        if (plan.printedBeforeInterrupt() != null || StringUtils.isBlank(rawMessage)) {
            return new Augmented(plan.message(), false);
        }
        if (!webSearchService.shouldSearch(rawMessage)) {
            return new Augmented(plan.message(), false);
        }
        String today = LocalDate.now().format(CHINESE_DATE);
        WebSearchService.SearchBundle bundle = webSearchService.retrieve(rawMessage);
        String refs = bundle.refs();
        if (refs.isBlank()) {
            String error = bundle.error();
            // 检索失败必须明说,否则模型会含糊地说"没检索到"
            if (error.isBlank() || error.startsWith("未检索到任何结果")) {
                return new Augmented(plan.message(), false);
            }
            return new Augmented("【系统已为你联网检索到以下参考资料,今天是" + today + "。】\n"
                    + "本次联网检索失败,原因是:" + error + "。\n"
                    + "请直接如实告知用户:联网检索当前不可用(原因:" + error + "),建议联系管理员处理;"
                    + "如果是余额或资源包类问题,明确提示需要充值或开通资源包;"
                    + "不要编造任何资料、版本号、日期或接口参数,也不要声称\"没有检索到相关资料\"。\n\n【用户问题】\n"
                    + plan.message(), true);
        }
        String askedDate = WebSearchService.extractAskedDate(rawMessage);
        String dateRule = askedDate == null
                ? "用户没有指定日期,按今天(" + today + ")的最新情况作答。"
                : "用户问的是 " + askedDate + " 的信息:只采用【资料发布日期】与该日期相符(或最接近)的资料,不要拿其他日期的报道充当。";
        String freshness = bundle.newestDate().isEmpty()
                ? "本次检索到的资料都没有标注发布日期,不要编造任何时间。"
                : "本次检索到的资料里,最新的【资料发布日期】是 " + bundle.newestDate() + ";"
                + "如果它早于用户问的日期(或早于今天),必须直接说明没检索到该日期的可靠资料,不要把旧资料改写成\"最新\"。";
        return new Augmented("【系统已为你联网检索到以下参考资料,今天是" + today + "。"
                + "资料已按发布日期从新到旧排序:多条资料结论冲突时,一律以排在前面的(最新)那条为准,排在后面的旧版本只能当历史背景。"
                + dateRule
                + freshness
                + "你的训练记忆比这些资料旧:资料里已经正式发布(GA/正式版/available now/已上 Maven Central)的版本就是当前最新稳定版,"
                + "不要因为记忆里没听过它就把它说成预览版、测试版或不存在,也不要把旧版本当成最新。"
                + "优先采用权威媒体与官方机构发布的信息;对仅出现在自媒体、聚合站或内容农场里的耸动细节(如未经证实的伤亡数字、名人言论)一律不要写入回复。"
                + "只能使用资料里明确出现的事实、数字与名称,不得补充资料中没有的细节,也不得自行推算或编造。"
                + "时间必须精准:涉及时间一律用资料里写明的具体日期并原样使用,不得改写、不得推算、不得含糊成\"近期/最近/上个月\";"
                + "严格区分【资料发布日期】与【事件发生时间】,不得把网页发布日期当成事件发生的时间;"
                + "不要把不同日期的事件合并成同一天或同一月;资料没写时间就只说事实、不给时间。"
                + "请只依据这些资料作答;发布日期仅供你判断哪条最新,不要展示给用户。"
                + "回复里不要出现来源、媒体名、发布日期、链接或[1][2]这类引用编号,也不要写\"以下是X年X月的…\"\"截至X年X月\"这类时间状语(除非用户明确问时间),直接给结论与要点。"
                + "资料里没有明确支持的信息,不得用记忆中的旧事件冒充\"今天/最新\",确实检索不到就如实说明。"
                + "只有本条消息开头的这段资料才是本轮检索结果;历史里如果出现其它参考资料(上一轮残留),一律忽略,不得当成本轮的资料。"
                + "不要复述本段参考资料原文】\n"
                + refs + "\n\n【用户问题】\n" + plan.message(), true);
    }

    private record Augmented(String message, boolean injected) {
    }

    private Flux<String> streamAnswer(String augmented, ContinueContext plan, RuntimeContext context) {
        return Flux.defer(() -> {
            // 屏蔽模型打出的伪检索标签
            ToolTagFilter tags = new ToolTagFilter();
            // 续写时屏蔽重复前缀
            ContinuationFilter filter = new ContinuationFilter(plan.printedBeforeInterrupt());
            // stream(...) 自 2.0 起废弃,改用 prepareRun
            AgentRun<AgentEvent> run = agentFactory.get().prepareRun(List.of(new UserMessage(augmented)), context);
            return run.stream()
                    .ofType(TextBlockDeltaEvent.class)
                    .map(TextBlockDeltaEvent::getDelta)
                    .filter(StringUtils::isNotEmpty)
                    .concatMap(text -> Flux.fromIterable(tags.accept(text)))
                    .concatWith(Flux.defer(() -> Flux.fromIterable(tags.flush())))
                    .concatMap(text -> Flux.fromIterable(filter.accept(text)))
                    .concatWith(Flux.defer(() -> Flux.fromIterable(filter.flush())))
                    // 前端断开时取消这一轮,避免 Agent 在后台跑完并落库
                    .doOnCancel(run::cancel);
        });
    }

    public List<ChatMessageVO> history(String username, String sessionId) {
        return loadState(resolveUserId(username), sessionId)
                .map(AgentState::getContext)
                .orElseGet(List::of)
                .stream()
                .filter(msg -> msg.getRole() == MsgRole.USER || msg.getRole() == MsgRole.ASSISTANT)
                .map(msg -> new ChatMessageVO(
                        msg.getRole() == MsgRole.USER ? "user" : "ai",
                        stripRefs(msg.getTextContent())))
                .toList();
    }

    /**
     * 用户只输入"继续"且上一条是被中止的半截回答时,附加续写锚点
     */
    private ContinueContext resolveContinueIntent(String userId, String sessionId, String message) {
        if (StringUtils.isBlank(message) || !CONTINUE_INTENTS.contains(message.trim().toLowerCase())) {
            return new ContinueContext(message, null);
        }
        List<Msg> context = loadState(userId, sessionId)
                .map(AgentState::getContext)
                .orElseGet(List::of);
        if (context.isEmpty()) {
            return new ContinueContext(message, null);
        }
        Msg tail = context.get(context.size() - 1);
        String text = tail.getTextContent();
        if (tail.getRole() != MsgRole.ASSISTANT || !StringUtils.contains(text, INTERRUPTED_MARK)) {
            return new ContinueContext(message, null);
        }
        String printed = text.substring(0, text.indexOf(INTERRUPTED_MARK));
        String anchor = printed.substring(Math.max(0, printed.length() - ANCHOR_CHARS));
        log.info("识别到续写意图,已附加续写锚点提示: userId={}, sessionId={}, printedLength={}", userId, sessionId, printed.length());
        String hinted = "【系统提示:你上一条回答因用户点击停止生成而中断,已经输出的结尾内容如下:\n"
                + "<<已输出结尾>>\n" + anchor + "\n<<已输出结尾>>\n"
                + "请紧接在这段内容之后继续写完剩余部分,直接从下一个要点或小节开始,"
                + "不要重复上面已经输出过的文字,不要重新写标题、开头和已完成的小节】\n"
                + message;
        return new ContinueContext(hinted, printed);
    }

    private record ContinueContext(String message, String printedBeforeInterrupt) {
    }

    /**
     * 屏蔽模型模仿输出的检索伪标签(整段丢弃)
     */
    private static final class ToolTagFilter {

        private static final List<String> PAIRED_TAGS = List.of("web_search", "web_search_result", "search", "tool_call");

        private final StringBuilder pending = new StringBuilder();

        private String closingTag;

        private int dropped;

        synchronized List<String> accept(String chunk) {
            pending.append(chunk);
            drain(false);
            return takeOutput();
        }

        synchronized List<String> flush() {
            drain(true);
            if (dropped > 0) {
                log.info("已屏蔽模型模仿输出的检索伪标签 {} 段", dropped);
            }
            return takeOutput();
        }

        /**
         * @param atEnd 流已结束时,残留的标签前缀直接丢弃
         */
        private void drain(boolean atEnd) {
            while (true) {
                if (closingTag != null) {
                    int end = pending.indexOf(closingTag);
                    if (end < 0) {
                        // 闭标签未到齐,保留末尾防切片拆开
                        if (pending.length() > closingTag.length()) {
                            pending.delete(0, pending.length() - closingTag.length() + 1);
                        }
                        return;
                    }
                    pending.delete(0, end + closingTag.length());
                    closingTag = null;
                    dropped++;
                    continue;
                }
                int hit = indexOfOpenTag();
                if (hit < 0) {
                    return;
                }
                int gt = pending.indexOf(">", hit);
                if (gt < hit) {
                    // > 还没来,等下一个切片
                    if (atEnd) {
                        pending.delete(hit, pending.length());
                    }
                    return;
                }
                pending.delete(hit, gt + 1);
                closingTag = null;
            }
        }

        private int indexOfOpenTag() {
            String text = pending.toString();
            for (String tag : PAIRED_TAGS) {
                int idx = text.indexOf("<" + tag + ">");
                if (idx >= 0) {
                    closingTag = "</" + tag + ">";
                    return idx;
                }
            }
            return -1;
        }

        private List<String> takeOutput() {
            if (pending.isEmpty()) {
                return List.of();
            }
            String out = pending.toString();
            pending.setLength(0);
            return List.of(out);
        }
    }

    /**
     * 续写去重:模型重讲已输出内容时,只下发新增部分
     */
    private static final class ContinuationFilter {

        /**
         * 重复不足这么多字视为巧合,全量下发
         */
        private static final int MIN_DUPLICATE = 30;

        private final String printed;

        private final StringBuilder pending = new StringBuilder();

        private int matched;

        private boolean passthrough;

        ContinuationFilter(String printed) {
            this.printed = printed;
            this.passthrough = StringUtils.isBlank(printed);
        }

        synchronized List<String> accept(String chunk) {
            if (passthrough) {
                return List.of(chunk);
            }
            pending.append(chunk);
            int limit = Math.min(pending.length(), printed.length());
            while (matched < limit && pending.charAt(matched) == printed.charAt(matched)) {
                matched++;
            }
            if (matched < pending.length()) {
                // 在旧内容结束前就分叉了
                passthrough = true;
                String out = matched >= MIN_DUPLICATE ? pending.substring(matched) : pending.toString();
                pending.setLength(0);
                return out.isEmpty() ? List.of() : List.of(out);
            }
            if (matched >= printed.length()) {
                // 旧内容已被全部重复,超出部分才是新增
                passthrough = true;
                String out = pending.substring(printed.length());
                pending.setLength(0);
                return out.isEmpty() ? List.of() : List.of(out);
            }
            // 仍在重复旧内容,继续缓冲
            return List.of();
        }

        synchronized List<String> flush() {
            if (passthrough || pending.isEmpty()) {
                return List.of();
            }
            // 整个输出都是旧内容的前缀:属于真重复则丢弃,否则补发
            String out = matched >= MIN_DUPLICATE ? "" : pending.toString();
            pending.setLength(0);
            return out.isEmpty() ? List.of() : List.of(out);
        }
    }

    public void appendInterruptedTurn(String username, String sessionId, String userMessage, String assistantMessage) {
        String userId = resolveUserId(username);
        AgentState state = loadState(userId, sessionId)
                .orElseGet(() -> AgentState.builder().userId(userId).sessionId(sessionId).build());
        List<Msg> context = state.contextMutable();
        Msg tail = context.isEmpty() ? null : context.get(context.size() - 1);
        if (tail != null && tail.getRole() == MsgRole.ASSISTANT) {
            log.info("会话末条已是完整回复,跳过补写: userId={}, sessionId={}", userId, sessionId);
            return;
        }
        // 用户问题可能已保存,只补 AI 半截内容
        boolean userAlreadySaved = tail != null && tail.getRole() == MsgRole.USER
                && Objects.equals(tail.getTextContent(), userMessage);
        if (!userAlreadySaved && StringUtils.isNotBlank(userMessage)) {
            context.add(new UserMessage(userMessage));
        }
        if (StringUtils.isNotBlank(assistantMessage)) {
            // 追加中断标记,后续"继续"时接着写而不是重讲
            context.add(new AssistantMessage(assistantMessage + INTERRUPTED_MARK));
        }
        saveState(userId, sessionId, state);
        log.info("已补写中断轮次: userId={}, sessionId={}, contextSize={}", userId, sessionId, context.size());
    }

    public void clearSessions(String username, List<String> sessionIds) {
        String userId = resolveUserId(username);
        sessionIds.stream()
                .filter(StringUtils::isNotBlank)
                .forEach(sessionId -> stateStore.delete(userId, sessionId));
    }
}
