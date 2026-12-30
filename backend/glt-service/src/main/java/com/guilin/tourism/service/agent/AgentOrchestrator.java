package com.guilin.tourism.service.agent;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.guilin.tourism.common.util.BizNoGenerator;
import com.guilin.tourism.domain.entity.agent.AgentAuditLog;
import com.guilin.tourism.domain.entity.agent.AgentMessage;
import com.guilin.tourism.domain.entity.agent.AgentSession;
import com.guilin.tourism.domain.mapper.agent.AgentAuditLogMapper;
import com.guilin.tourism.domain.mapper.agent.AgentMessageMapper;
import com.guilin.tourism.domain.mapper.agent.AgentSessionMapper;
import com.guilin.tourism.service.agent.llm.LlmClient;
import com.guilin.tourism.service.agent.llm.LlmClientRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 智能体编排器——把「提示词 → 意图识别 → 取数 → 大模型总结」串起来。
 *
 * <p>完整链路（也是答辩时要讲清楚的主线）：</p>
 * <pre>
 *  用户提问
 *   → 加载会话与历史槽位
 *   → 意图识别（规则优先，未命中再由大模型兜底）
 *   → 权限校验（游客 / 运营 / 管理员三档）
 *   → 工具白名单校验 + 必填槽位校验
 *   → 由程序执行参数化查询（大模型碰不到数据库）
 *   → 取数结果 + 原始问题交给大模型润色成自然语言
 *   → 防幻觉校验（回答中的数字必须来自取数结果）
 *   → 落库（会话 / 消息 / 审计）并返回
 * </pre>
 */
@Service
public class AgentOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(AgentOrchestrator.class);

    private static final Duration PENDING_TTL = Duration.ofMinutes(10);
    /** 所有「需要二次确认」的写工具：确认入口只接受这些编码，避免前端伪造任意动作 */
    private static final Set<String> WRITE_TOOLS = Set.of("spot.create", "notice.publish",
            "spot.update", "spot.offline", "notice.delete", "batch.import", "product.shelf", "product.audit");

    /**
     * 过程监听：把「识别意图 → 校验权限 → 查询数据 → 生成回答 → 校验一致性」这些
     * 真实执行阶段实时抛给前端，让管理者看到系统在做什么（流式接口用）。
     */
    public interface ProgressListener {
        void onStep(String step, String detail);
    }

    /** 智能体调用入参（由控制器根据登录态构造，权限等级由服务端判定） */
    public record ChatCommand(String sessionNo, String message, Long userId, AgentPermission permission,
                              String channel, String operator, String roleName, String scope, String personaName,
                              Long spotId, Double lat, Double lng) {

        /** 兼容旧调用点：不带定位时按「没有坐标」处理 */
        public ChatCommand(String sessionNo, String message, Long userId, AgentPermission permission,
                           String channel, String operator, String roleName, String scope, String personaName,
                           Long spotId) {
            this(sessionNo, message, userId, permission, channel, operator, roleName, scope, personaName,
                    spotId, null, null);
        }
    }

    /** 智能体返回结构 */
    public record ChatResponse(String sessionNo, String answer, String intent, String intentLabel,
                               String tool, String permission, boolean grounded, List<String> suspicious,
                               String groundingMessage, String provider, String model, boolean fallback,
                               String fallbackReason, long latencyMs, Object data,
                               List<String> tableColumns, List<List<String>> tableRows, String sql,
                               boolean needConfirm, Map<String, Object> pendingAction, List<String> suggestions,
                               boolean blocked, String blockReason, int messageCount) {
    }

    private final AgentIntentResolver resolver;
    private final AgentToolRegistry registry;
    private final AgentPromptService promptService;
    private final AgentQueryService queryService;
    private final Text2SqlService text2SqlService;
    private final AnswerGroundingChecker groundingChecker;
    private final LlmClientRouter llmRouter;
    private final AgentSessionMapper sessionMapper;
    private final AgentMessageMapper messageMapper;
    private final AgentAuditLogMapper auditMapper;
    private final ObjectMapper objectMapper;

    public AgentOrchestrator(AgentIntentResolver resolver, AgentToolRegistry registry,
                             AgentPromptService promptService, AgentQueryService queryService,
                             Text2SqlService text2SqlService, AnswerGroundingChecker groundingChecker,
                             LlmClientRouter llmRouter, AgentSessionMapper sessionMapper,
                             AgentMessageMapper messageMapper, AgentAuditLogMapper auditMapper,
                             ObjectMapper objectMapper) {
        this.resolver = resolver;
        this.registry = registry;
        this.promptService = promptService;
        this.queryService = queryService;
        this.text2SqlService = text2SqlService;
        this.groundingChecker = groundingChecker;
        this.llmRouter = llmRouter;
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.auditMapper = auditMapper;
        this.objectMapper = objectMapper;
    }

    /* ================== 主流程 ================== */

    public ChatResponse chat(ChatCommand cmd) {
        return chat(cmd, null);
    }

    /** 带进度回调的对话：每个阶段都会实时通知调用方 */
    public ChatResponse chat(ChatCommand cmd, ProgressListener listener) {
        long started = System.currentTimeMillis();
        String question = cmd.message() == null ? "" : cmd.message().trim();
        AgentSession session = loadOrCreateSession(cmd, question);
        // 数据范围随登录态带入：景区管理员只查得到自己景区的客流
        AgentQueryService.Context ctx = new AgentQueryService.Context(
                cmd.userId(), cmd.permission(), cmd.spotId(), cmd.operator());

        saveMessage(session.getId(), "user", question, null, null, null, null, null, 0);

        // 1) 意图识别（规则优先，附带注入 / 高危检测）
        Map<String, Object> previous = parseSlots(session.getSlotsJson());
        AgentIntentResolver.Understanding understanding =
                resolver.resolve(question, queryService.knownNames(), previous);
        AgentIntent intent = understanding.intent();
        step(listener, "识别意图", intent.getLabel() + "（" + understanding.matchedRule() + "）");

        if (understanding.injection()) {
            return blocked(session, cmd, question, intent, "检测到试图修改智能体设定的请求，已拒绝。"
                    + "我可以帮你查景点、路线、住宿，或者查询平台经营数据。",
                    "提示词注入话术：" + understanding.matchedRule(), started);
        }
        if (understanding.dangerous()) {
            return blocked(session, cmd, question, intent,
                    "这条指令会成批清空数据，智能体不执行。单条的新增、修改、上下架可以这样说，"
                            + "例如「把象鼻山门票改成 60 元」「把竹筒饭套餐下架」，我会先给你确认卡片。",
                    "成批/不可逆写操作关键词：" + understanding.matchedRule(), started);
        }

        // 2) 规则未识别时，让远程大模型兜底判断一次
        String matchedRule = understanding.matchedRule();
        if (intent == AgentIntent.UNKNOWN && llmRouter.remoteEnabled()) {
            AgentIntent predicted = llmClassify(question);
            if (predicted != null) {
                intent = predicted;
                matchedRule = "远程大模型意图判定";
            }
        }

        // 3) 权限校验
        step(listener, "校验权限", "当前身份 " + cmd.permission().getLabel()
                + "，该能力要求 " + intent.getPermission().getLabel());
        if (!cmd.permission().covers(intent.getPermission())) {
            return blocked(session, cmd, question, intent,
                    "当前身份是「" + cmd.permission().getLabel() + "」，没有执行「" + intent.getLabel()
                            + "」的权限。如果你是平台管理员，请登录管理端后再试。",
                    "越权访问：需要 " + intent.getPermission().getLabel(), started);
        }

        AgentToolRegistry.Tool tool = registry.find(intent.getToolCode());
        if (tool == null) {
            return unknown(session, cmd, question, intent, started);
        }

        Map<String, Object> slots = new LinkedHashMap<>(understanding.slots());
        slots.put("_lastIntent", intent.name());
        slots.put("_question", question);
        // 浏览器定位随每次请求带上：不解码、不落库，只用于「附近/我在哪」这类当次查询
        if (cmd.lat() != null && cmd.lng() != null) {
            slots.put("lat", cmd.lat());
            slots.put("lng", cmd.lng());
        }

        // 4) 用户明确说了一个平台里没有的景点：如实告知，不拿别的景点凑数
        if (slots.get("unknownEntity") != null
                && (intent == AgentIntent.SPOT_INFO || intent == AgentIntent.SPOT_RECOMMEND)) {
            String name = String.valueOf(slots.get("unknownEntity"));
            String answer = "抱歉，平台数据里没有查到「" + name + "」，暂无该资源。"
                    + "你可以换个名称再问我，或者让我按亲子、老年、摄影等人群偏好推荐桂林的景点。";
            persistSlots(session, slots);
            saveMessage(session.getId(), "assistant", answer, intent.getCode(), tool.code(), null,
                    "data-guard", 1, System.currentTimeMillis() - started);
            audit(session, cmd, question, intent, tool.code(), null, true,
                    "请求了平台不存在的景点：" + name, 0, System.currentTimeMillis() - started);
            return new ChatResponse(session.getSessionNo(), answer, intent.getCode(), intent.getLabel(),
                    tool.code(), cmd.permission().name(), true, List.of(), "未取数，平台无该资源",
                    "data-guard", null, false, null, System.currentTimeMillis() - started,
                    null, List.of(), List.of(), null, false, null, suggestions(intent), false, null,
                    session.getMessageCount());
        }

        // 5) Text2SQL：先补全 SQL（用户直接给了就用用户的，否则编译/生成）
        if (intent == AgentIntent.SQL_QUERY) {
            String sql = text2SqlService.looksLikeSql(question)
                    ? text2SqlService.extractSql(question)
                    : text2SqlService.compileFromQuestion(question);
            slots.put("sql", sql);
        }

        // 5) 必填槽位校验：缺参数先反问，不猜
        List<String> missing = missingSlots(tool, slots);
        if (!missing.isEmpty()) {
            String ask = askForSlots(tool, missing);
            persistSlots(session, slots);
            saveMessage(session.getId(), "assistant", ask, intent.getCode(), tool.code(), null,
                    llmRouter.activeProvider(), null, System.currentTimeMillis() - started);
            audit(session, cmd, question, intent, tool.code(), null, true, "缺少参数：" + String.join("、", missing),
                    0, System.currentTimeMillis() - started);
            return new ChatResponse(session.getSessionNo(), ask, intent.getCode(), intent.getLabel(),
                    tool.code(), cmd.permission().name(), true, List.of(), "未取数，正在补全参数",
                    llmRouter.activeProvider(), llmRouter.modelName(), false, null,
                    System.currentTimeMillis() - started, null, List.of(), List.of(), null,
                    false, null, suggestions(intent), false, null, session.getMessageCount());
        }

        // 6) 高危写操作：生成待确认动作，等用户确认后才执行
        if (tool.highRisk()) {
            Map<String, Object> action = new LinkedHashMap<>();
            action.put("actionId", BizNoGenerator.next("AC"));
            action.put("toolCode", tool.code());
            action.put("slots", new LinkedHashMap<>(slots));
            action.put("createdAt", LocalDateTime.now().toString());
            session.setPendingAction(writeJson(action));
            session.setSlotsJson(writeJson(slots));
            session.setUpdatedAt(LocalDateTime.now());
            sessionMapper.updateById(session);

            String preview = "我准备执行一个写操作，请你确认：\n" + describeAction(tool.code(), slots)
                    + "\n\n确认后我会立即执行，并记录到操作审计里。";
            saveMessage(session.getId(), "assistant", preview, intent.getCode(), tool.code(), null,
                    llmRouter.activeProvider(), null, System.currentTimeMillis() - started);
            audit(session, cmd, question, intent, tool.code(), null, true, "高危操作待二次确认", 0,
                    System.currentTimeMillis() - started);
            return new ChatResponse(session.getSessionNo(), preview, intent.getCode(), intent.getLabel(),
                    tool.code(), cmd.permission().name(), true, List.of(), "等待用户确认",
                    llmRouter.activeProvider(), llmRouter.modelName(), false, null,
                    System.currentTimeMillis() - started, null, List.of(), List.of(), null,
                    true, action, suggestions(intent), false, null, session.getMessageCount());
        }

        // 7) 执行只读取数
        step(listener, "查询平台数据", "调用能力 " + tool.code() + "（" + tool.name() + "）");
        AgentQueryService.ToolResult result;
        try {
            result = queryService.execute(intent, slots, ctx);
        } catch (Exception e) {
            log.error("[agent] 工具执行失败 {}", tool.code(), e);
            result = AgentQueryService.ToolResult.empty();
        }

        // Text2SQL 被安全策略拦截
        if (result.dataText() != null && result.dataText().startsWith("__BLOCKED__")) {
            String reason = result.dataText().substring("__BLOCKED__".length());
            return blocked(session, cmd, question, intent,
                    "这条查询被安全策略拦截了：" + reason + "。智能体只允许执行只读 SELECT 查询。",
                    "Text2SQL 安全拦截：" + reason, started);
        }

        step(listener, "取数完成", result.rowCount() > 0 ? ("命中 " + result.rowCount() + " 条平台数据") : "平台暂无匹配数据");

        // 8) 交给大模型总结（远程不可用时自动降级为本地模板）
        String systemPrompt = promptService.systemPrompt(cmd.permission(), cmd.personaName(),
                cmd.operator(), cmd.roleName(), cmd.scope());
        String userPrompt = promptService.userPrompt(question, intent, result.dataText());
        LlmClient.LlmReply reply = llmRouter.chat(
                new LlmClient.LlmRequest(systemPrompt, userPrompt, tool.code(), intent.getCode(), result.dataText()));

        // 9) 防幻觉校验
        step(listener, "生成回答", reply.fallback() ? "远程模型不可用，已用本地模板" : ("由 " + reply.provider() + " 生成"));
        AnswerGroundingChecker.Grounding grounding = groundingChecker.check(reply.content(), result.dataText());
        step(listener, "校验数据一致性", grounding.grounded() ? "回答中的数字均可在平台数据中溯源" : grounding.message());
        String answer = reply.content();
        if (!grounding.grounded()) {
            answer = answer + "\n\n⚠️ 提示：" + grounding.message() + "，请以平台数据为准。";
        }

        persistSlots(session, slots);
        saveMessage(session.getId(), "assistant", answer, intent.getCode(), tool.code(),
                summarizeData(result.data()), reply.provider(), grounding.grounded() ? 1 : 0,
                System.currentTimeMillis() - started);
        audit(session, cmd, question, intent, tool.code(), result.queryText(), true, null,
                result.rowCount(), System.currentTimeMillis() - started);

        TableView table = toTable(result.data());
        return new ChatResponse(session.getSessionNo(), answer, intent.getCode(), intent.getLabel(),
                tool.code(), cmd.permission().name(), grounding.grounded(), grounding.suspiciousNumbers(),
                grounding.message(), reply.provider(), reply.model(), reply.fallback(), reply.fallbackReason(),
                reply.latencyMs(), result.data(), table.columns(), table.rows(), result.queryText(),
                false, null, suggestions(intent), false, null, session.getMessageCount());
    }

    /** 二次确认后执行高危动作 */
    public ChatResponse confirm(String sessionNo, boolean approved, Long userId, AgentPermission permission) {
        long started = System.currentTimeMillis();
        AgentSession session = sessionMapper.selectOne(Wrappers.<AgentSession>lambdaQuery()
                .eq(AgentSession::getSessionNo, sessionNo).last("LIMIT 1"));
        if (session == null) {
            throw new IllegalArgumentException("会话不存在");
        }
        Map<String, Object> action = parseSlots(session.getPendingAction());
        if (action.isEmpty()) {
            return simpleResponse(session, permission, "当前没有等待确认的操作。", started);
        }
        String toolCode = String.valueOf(action.get("toolCode"));
        Object created = action.get("createdAt");
        boolean expired = created != null && LocalDateTime.parse(String.valueOf(created))
                .plus(PENDING_TTL).isBefore(LocalDateTime.now());

        session.setPendingAction(null);
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.updateById(session);

        if (!approved) {
            saveMessage(session.getId(), "assistant", "好的，已取消该操作，没有对数据做任何修改。", null, toolCode,
                    null, llmRouter.activeProvider(), 1, System.currentTimeMillis() - started);
            audit(session, null, "用户取消高危操作：" + toolCode, AgentIntent.SPOT_CREATE, toolCode,
                    null, true, "用户取消", 0, System.currentTimeMillis() - started);
            return simpleResponse(session, permission, "已取消，未修改任何数据。", started);
        }
        if (expired) {
            return simpleResponse(session, permission, "该操作已超过 10 分钟确认时限，已自动取消，请重新发起。", started);
        }
        AgentToolRegistry.Tool pendingTool = registry.find(toolCode);
        if (pendingTool == null || !WRITE_TOOLS.contains(toolCode)) {
            return simpleResponse(session, permission, "该操作类型不支持确认执行，已忽略。", started);
        }
        // 按工具自身的权限要求判断，而不是统一要求管理员——运营可以审商品、上下架
        if (!permission.covers(pendingTool.permission())) {
            return simpleResponse(session, permission, "当前身份没有执行「" + pendingTool.name() + "」的权限。", started);
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> slots = action.get("slots") instanceof Map
                ? (Map<String, Object>) action.get("slots") : Map.of();
        AgentQueryService.ToolResult result = queryService.executeConfirmedAction(
                toolCode, slots, new AgentQueryService.Context(userId, permission, null, null));

        String answer = result.dataText() == null || result.dataText().isBlank()
                ? "操作未能完成，请检查参数后重试。" : result.dataText();
        saveMessage(session.getId(), "assistant", answer, null, toolCode, summarizeData(result.data()),
                llmRouter.activeProvider(), 1, System.currentTimeMillis() - started);
        audit(session, null, "确认执行高危操作：" + toolCode, AgentIntent.SPOT_CREATE, toolCode,
                null, true, null, result.rowCount(), System.currentTimeMillis() - started);

        TableView table = toTable(result.data());
        return new ChatResponse(session.getSessionNo(), answer, "ACTION_DONE", "高危操作已执行", toolCode,
                permission.name(), true, List.of(), "已执行并留痕", llmRouter.activeProvider(),
                llmRouter.modelName(), false, null, System.currentTimeMillis() - started,
                result.data(), table.columns(), table.rows(), null, false, null,
                List.of("查看审计日志", "再去统计一下订单"), false, null, session.getMessageCount());
    }
    /** 通知进度；监听器异常不能影响主流程 */
    private void step(ProgressListener listener, String step, String detail) {
        if (listener == null) {
            return;
        }
        try {
            listener.onStep(step, detail);
        } catch (Exception ignored) {
            // 前端断开连接等情况忽略
        }
    }

    /* ================== 一键执行（洞察简报里的建议动作） ================== */

    /**
     * 执行洞察简报里的建议动作。
     *
     * <p>与对话式提问共用同一套权限校验、工具白名单与审计逻辑，
     * 但要求动作必须是注册表里的高危工具（例如发布公告），不允许任意字符串。</p>
     */
    public ChatResponse executeQuickAction(String toolCode, Map<String, Object> params, ChatCommand cmd) {
        long started = System.currentTimeMillis();
        AgentToolRegistry.Tool tool = registry.find(toolCode);
        if (tool == null || !tool.highRisk()) {
            throw new IllegalArgumentException("不支持的一键操作：" + toolCode);
        }
        if (!cmd.permission().covers(tool.permission())) {
            throw new IllegalArgumentException("当前身份是「" + cmd.permission().getLabel()
                    + "」，没有执行「" + tool.name() + "」的权限");
        }
        Map<String, Object> slots = new LinkedHashMap<>(params == null ? Map.of() : params);
        slots.remove("_lastIntent");
        slots.put("_lastIntent", "QUICK_ACTION");

        AgentQueryService.ToolResult result = queryService.executeConfirmedAction(tool.code(), slots,
                new AgentQueryService.Context(cmd.userId(), cmd.permission(), cmd.spotId(), cmd.operator()));

        String answer = result.dataText() == null || result.dataText().isBlank()
                ? "操作未能完成，请检查参数" : result.dataText();
        AgentSession session = loadOrCreateSession(cmd, "一键操作：" + tool.name());
        saveMessage(session.getId(), "user", "一键操作：" + tool.name(),
                "QUICK_ACTION", tool.code(), null, null, null, 0);
        saveMessage(session.getId(), "assistant", answer, "QUICK_ACTION", tool.code(),
                summarizeData(result.data()), llmRouter.activeProvider(), 1,
                System.currentTimeMillis() - started);
        audit(session, cmd, "一键操作：" + tool.name(), null, tool.code(), null, true,
                "来自洞察简报的一键执行", result.rowCount(), System.currentTimeMillis() - started);

        TableView table = toTable(result.data());
        return new ChatResponse(session.getSessionNo(), answer, "QUICK_ACTION", "一键执行",
                tool.code(), cmd.permission().name(), true, List.of(), "已执行并留痕",
                llmRouter.activeProvider(), llmRouter.modelName(), false, null,
                System.currentTimeMillis() - started, result.data(), table.columns(), table.rows(),
                null, false, null, List.of("查看调用审计"), false, null, session.getMessageCount());
    }

    /* ================== 会话与落库 ================== */

    private AgentSession loadOrCreateSession(ChatCommand cmd, String question) {
        if (cmd.sessionNo() != null && !cmd.sessionNo().isBlank()) {
            AgentSession exist = sessionMapper.selectOne(Wrappers.<AgentSession>lambdaQuery()
                    .eq(AgentSession::getSessionNo, cmd.sessionNo()).last("LIMIT 1"));
            if (exist != null) {
                return exist;
            }
        }
        AgentSession session = new AgentSession();
        session.setSessionNo(BizNoGenerator.next("AG"));
        session.setUserId(cmd.userId());
        session.setAgentRole(cmd.permission().name());
        session.setChannel(cmd.channel() == null ? "ADMIN" : cmd.channel());
        session.setTitle(question.length() > 24 ? question.substring(0, 24) : question);
        session.setSlotsJson("{}");
        session.setMessageCount(0);
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.insert(session);
        return session;
    }

    private void persistSlots(AgentSession session, Map<String, Object> slots) {
        session.setSlotsJson(writeJson(slots));
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.updateById(session);
    }

    private void saveMessage(Long sessionId, String role, String content, String intent, String toolCode,
                             String dataJson, String provider, Integer grounded, long latencyMs) {
        AgentMessage message = new AgentMessage();
        message.setSessionId(sessionId);
        message.setRole(role);
        message.setContent(content);
        message.setIntent(intent);
        message.setToolCode(toolCode);
        message.setDataJson(dataJson);
        message.setProvider(provider);
        message.setGrounded(grounded);
        message.setLatencyMs((int) Math.min(latencyMs, Integer.MAX_VALUE));
        message.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(message);

        AgentSession session = sessionMapper.selectById(sessionId);
        if (session != null) {
            session.setMessageCount((session.getMessageCount() == null ? 0 : session.getMessageCount()) + 1);
            session.setUpdatedAt(LocalDateTime.now());
            sessionMapper.updateById(session);
        }
    }

    /** 每次提问都写审计：谁问的、什么角色、命中什么工具、有没有被拦 */
    private void audit(AgentSession session, ChatCommand cmd, String question, AgentIntent intent,
                       String toolCode, String queryText, boolean allowed, String blockReason,
                       int rowCount, long costMs) {
        AgentAuditLog logRow = new AgentAuditLog();
        logRow.setSessionNo(session.getSessionNo());
        logRow.setUserId(cmd == null ? session.getUserId() : cmd.userId());
        logRow.setUserName(cmd == null ? null : cmd.operator());
        logRow.setAgentRole(cmd == null ? session.getAgentRole() : cmd.permission().name());
        logRow.setChannel(cmd == null ? session.getChannel() : cmd.channel());
        logRow.setQuestion(question);
        logRow.setIntent(intent == null ? null : intent.getCode());
        logRow.setToolCode(toolCode);
        logRow.setQueryText(queryText);
        logRow.setAllowed(allowed ? 1 : 0);
        logRow.setBlockReason(blockReason);
        logRow.setRowCount(rowCount);
        logRow.setCostMs((int) Math.min(costMs, Integer.MAX_VALUE));
        logRow.setCreatedAt(LocalDateTime.now());
        auditMapper.insert(logRow);
    }

    /* ================== 拒绝 / 兜底 ================== */

    private ChatResponse blocked(AgentSession session, ChatCommand cmd, String question,
                                 AgentIntent intent, String answer, String reason, long started) {
        persistSlots(session, parseSlots(session.getSlotsJson()));
        saveMessage(session.getId(), "assistant", answer, intent.getCode(), null, null,
                "security-guard", 1, System.currentTimeMillis() - started);
        audit(session, cmd, question, intent, null, null, false, reason, 0, System.currentTimeMillis() - started);
        return new ChatResponse(session.getSessionNo(), answer, intent.getCode(), intent.getLabel(),
                null, cmd.permission().name(), true, List.of(), "安全策略拦截：" + reason,
                "security-guard", null, false, null, System.currentTimeMillis() - started,
                null, List.of(), List.of(), null, false, null,
                List.of("你能做什么？", "帮我查景点门票", "帮我统计本周订单"), true, reason,
                session.getMessageCount());
    }

    private ChatResponse unknown(AgentSession session, ChatCommand cmd, String question,
                                 AgentIntent intent, long started) {
        String answer = "抱歉，我暂时没理解这个问题。我是桂林智慧旅游平台的智能助手，"
                + "可以帮你查景点票价、推荐景点、找民宿酒店、看实时客流、规划行程、查订单；"
                + "管理端还可以做订单与客流统计、分析游客画像。你也可以直接问我「你能做什么」。";
        persistSlots(session, parseSlots(session.getSlotsJson()));
        saveMessage(session.getId(), "assistant", answer, intent.getCode(), null, null,
                llmRouter.activeProvider(), 1, System.currentTimeMillis() - started);
        audit(session, cmd, question, intent, null, null, true, "未识别意图", 0,
                System.currentTimeMillis() - started);
        return new ChatResponse(session.getSessionNo(), answer, intent.getCode(), intent.getLabel(),
                null, cmd.permission().name(), true, List.of(), "未识别意图，未取数",
                llmRouter.activeProvider(), llmRouter.modelName(), false, null,
                System.currentTimeMillis() - started, null, List.of(), List.of(), null, false, null,
                suggestions(AgentIntent.HELP), false, null, session.getMessageCount());
    }

    private ChatResponse simpleResponse(AgentSession session, AgentPermission permission,
                                        String answer, long started) {
        return new ChatResponse(session.getSessionNo(), answer, "INFO", "提示信息",
                null, permission.name(), true, List.of(), "无取数", llmRouter.activeProvider(),
                llmRouter.modelName(), false, null, System.currentTimeMillis() - started,
                null, List.of(), List.of(), null, false, null, List.of(), false, null,
                session.getMessageCount());
    }

    /* ================== 槽位与提示 ================== */

    private List<String> missingSlots(AgentToolRegistry.Tool tool, Map<String, Object> slots) {
        List<String> missing = new ArrayList<>();
        for (String key : tool.required()) {
            Object value = slots.get(key);
            if (value == null || String.valueOf(value).isBlank()) {
                missing.add(key);
            }
        }
        return missing;
    }

    private String askForSlots(AgentToolRegistry.Tool tool, List<String> missing) {
        StringBuilder sb = new StringBuilder("我还需要确认几个信息才能帮你完成：\n");
        for (String key : missing) {
            sb.append("• ").append(slotLabel(key)).append('\n');
        }
        sb.append("\n例如你可以这样说：「").append(tool.sample()).append("」。");
        return sb.toString();
    }

    private String slotLabel(String key) {
        return switch (key) {
            case "days" -> "计划玩几天（半天 / 1 天 / 2 天…）";
            case "spotName" -> "景点名称";
            case "ticketPrice" -> "门票价格（元）";
            case "targetPrice" -> "新的门票价格（元）";
            case "productName" -> "商品名称";
            case "action" -> "动作（上架 / 下架 / 通过 / 驳回）";
            case "rows" -> "要导入的数据，每行「名称,门票价,所属景区」";
            case "title" -> "公告标题";
            case "sql" -> "想查询的字段或直接给出 SELECT 语句";
            default -> key;
        };
    }

    private String describeAction(String toolCode, Map<String, Object> slots) {
        if ("spot.create".equals(toolCode)) {
            return "• 操作：新增景点\n"
                    + "• 景点名称：" + slots.get("spotName") + "\n"
                    + "• 门票价格：" + slots.get("ticketPrice") + " 元\n"
                    + "• 说明：新景点会上架并参与小程序展示与路线规划";
        }
        if ("notice.publish".equals(toolCode)) {
            return "• 操作：发布景区公告（置顶）\n"
                    + "• 公告标题：" + slots.get("title") + "\n"
                    + "• 说明：公告发布后会推送为小程序首页弹窗";
        }
        if ("spot.update".equals(toolCode)) {
            return "• 操作：修改景点门票价格\n"
                    + "• 景点：" + name(slots) + "\n"
                    + "• 新价格：" + slots.get("targetPrice") + " 元\n"
                    + "• 说明：改完立即生效，已支付的历史订单不受影响";
        }
        if ("spot.offline".equals(toolCode)) {
            return "• 操作：下架景点（停止参与新行程）\n"
                    + "• 对象：" + name(slots) + "\n"
                    + "• 说明：小程序不再展示该点位，已生成的行程保留";
        }
        if ("notice.delete".equals(toolCode)) {
            return "• 操作：删除公告\n"
                    + "• 公告：" + name(slots) + "\n"
                    + "• 说明：删除后小程序首页不再展示，操作会写入审计日志";
        }
        if ("product.shelf".equals(toolCode)) {
            return "• 操作：商品" + actionText(slots) + "\n"
                    + "• 商品：" + name(slots) + "\n"
                    + "• 说明：上下架直接影响小程序商城的可售状态";
        }
        if ("product.audit".equals(toolCode)) {
            return "• 操作：商品审核" + ("驳回".equals(String.valueOf(slots.get("action"))) ? "驳回" : "通过") + "\n"
                    + "• 商品：" + name(slots) + "\n"
                    + "• 说明：审核通过会自动上架；驳回会退回农户补充材料";
        }
        if ("batch.import".equals(toolCode)) {
            Object raw = slots.get("rows");
            int count = raw instanceof java.util.List<?> list ? list.size()
                    : raw == null ? 0 : String.valueOf(raw).split("[\n;；]+").length;
            return "• 操作：批量导入景点\n"
                    + "• 条数：约 " + count + " 条（格式「名称,门票价,所属景区」）\n"
                    + "• 说明：逐条写入，失败的条目会在结果里单独列出";
        }
        return "• 操作：" + toolCode;
    }

    private static String name(Map<String, Object> slots) {
        for (String key : List.of("targetName", "spotName", "productName", "title")) {
            Object value = slots.get(key);
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value);
            }
        }
        return "（未识别到名称）";
    }

    private static String actionText(Map<String, Object> slots) {
        return "下架".equals(String.valueOf(slots.get("action"))) ? "下架" : "上架";
    }

    private List<String> suggestions(AgentIntent intent) {
        return switch (intent) {
            case SPOT_INFO, SPOT_RECOMMEND -> List.of("帮我规划包含它的路线", "附近有什么民宿", "现在那边人多吗");
            case STAY_QUERY -> List.of("附近有什么好吃的", "帮我规划两天行程", "有什么乡村体验");
            case FOOD_QUERY -> List.of("推荐附近的民宿", "有什么助农特产", "帮我安排半日游");
            case RURAL_QUERY -> List.of("有什么土特产可以买", "乡村点位怎么去", "帮我规划乡村路线");
            case CROWD_QUERY -> List.of("帮我避开高人流规划路线", "最近的客流趋势", "这个景区门票多少钱");
            case ROUTE_PLAN -> List.of("再慢一点、少走路", "加上美食点位", "帮我查附近民宿");
            case ORDER_MINE -> List.of("订单退款怎么处理", "再看看助农商品", "帮我规划行程");
            case ORDER_STATS -> List.of("查询已支付订单明细", "助农商品销量排行", "分析游客画像");
            case ORDER_LIST -> List.of("统计本周订单", "待退款订单有哪些", "导出订单报表");
            case TRAFFIC_STATS -> List.of("分析游客画像", "统计本周订单", "哪个景区客流最高");
            case VISITOR_PROFILE -> List.of("助农商品销量排行", "统计本周订单", "最近的客流趋势");
            case PRODUCT_STATS -> List.of("统计本周订单", "有哪些待审核商品", "分析游客画像");
            case SQL_QUERY -> List.of("查询本月订单金额最高的前5个商品", "查询各景区订单量", "查询门票价格排行");
            default -> List.of("你能做什么？", "帮我规划桂林3天2000元的行程", "推荐遇龙河附近的民宿");
        };
    }

    /* ================== 表格与 JSON ================== */

    private record TableView(List<String> columns, List<List<String>> rows) {
    }

    /** 把取数结果转成前端可直接渲染的表格 */
    @SuppressWarnings("unchecked")
    private TableView toTable(Object data) {
        if (data instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map) {
            Set<String> columns = new LinkedHashSet<>();
            for (Object item : list) {
                columns.addAll(((Map<String, Object>) item).keySet());
            }
            List<String> cols = new ArrayList<>(columns);
            List<List<String>> rows = new ArrayList<>();
            for (Object item : list) {
                Map<String, Object> map = (Map<String, Object>) item;
                List<String> row = new ArrayList<>();
                for (String col : cols) {
                    row.add(map.get(col) == null ? "" : String.valueOf(map.get(col)));
                }
                rows.add(row);
            }
            return new TableView(cols, rows);
        }
        if (data instanceof Map<?, ?> map) {
            // 即席查询（Text2SQL）的结果形如 {sql, columns, rows, rowCount, chart}：
            // 直接把查询结果本身作为表格，前端才能按真实列名（景区 / 订单数 / 金额）渲染，
            // 而不是把整行数据塞进「字段 / 值」两格里。
            Object innerColumns = map.get("columns");
            Object innerRows = map.get("rows");
            if (innerColumns instanceof List<?> columnList && !columnList.isEmpty()
                    && innerRows instanceof List<?> rowList && !rowList.isEmpty()
                    && rowList.get(0) instanceof List) {
                List<String> cols = new ArrayList<>();
                for (Object column : columnList) {
                    cols.add(column == null ? "" : String.valueOf(column));
                }
                List<List<String>> rows = new ArrayList<>();
                for (Object item : rowList) {
                    List<String> row = new ArrayList<>();
                    for (Object cell : (List<?>) item) {
                        row.add(cell == null ? "" : String.valueOf(cell));
                    }
                    rows.add(row);
                }
                return new TableView(cols, rows);
            }
            List<String> cols = List.of("字段", "值");
            List<List<String>> rows = new ArrayList<>();
            map.forEach((k, v) -> rows.add(List.of(String.valueOf(k),
                    v == null ? "" : String.valueOf(v))));
            return new TableView(cols, rows);
        }
        return new TableView(List.of(), List.of());
    }

    private String summarizeData(Object data) {
        if (data == null) {
            return null;
        }
        String json = writeJson(data);
        return json.length() > 4000 ? json.substring(0, 4000) + "…" : json;
    }

    private Map<String, Object> parseSlots(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }

    /** 远程大模型兜底意图判定：让模型在一组固定编码里选一个 */
    private AgentIntent llmClassify(String question) {
        StringBuilder codes = new StringBuilder();
        for (AgentIntent intent : AgentIntent.values()) {
            if (intent != AgentIntent.UNKNOWN && intent != AgentIntent.BLOCKED_REQUEST
                    && intent != AgentIntent.DANGEROUS_OP) {
                codes.append(intent.name()).append("、");
            }
        }
        String prompt = "请判断下面这句用户提问属于哪个意图，只回答意图编码本身，不要解释。\n"
                + "可选编码：" + codes + "UNKNOWN\n用户提问：" + question;
        LlmClient.LlmReply reply = llmRouter.chat(new LlmClient.LlmRequest(
                "你是意图分类器，只输出编码。", prompt, null, null, null));
        if (reply.content() == null) {
            return null;
        }
        String text = reply.content().toUpperCase();
        for (AgentIntent intent : AgentIntent.values()) {
            if (text.contains(intent.name()) && intent != AgentIntent.UNKNOWN) {
                return intent;
            }
        }
        return null;
    }
}
