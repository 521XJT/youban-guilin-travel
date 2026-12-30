package com.guilin.tourism.api.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.api.security.SecurityUtils;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.security.LoginUser;
import com.guilin.tourism.domain.entity.agent.AgentAuditLog;
import com.guilin.tourism.domain.entity.agent.AgentMessage;
import com.guilin.tourism.domain.entity.agent.AgentSession;
import com.guilin.tourism.domain.mapper.agent.AgentAuditLogMapper;
import com.guilin.tourism.domain.mapper.agent.AgentMessageMapper;
import com.guilin.tourism.domain.mapper.agent.AgentSessionMapper;
import com.guilin.tourism.service.agent.AgentIntent;
import com.guilin.tourism.service.agent.AgentOrchestrator;
import com.guilin.tourism.service.agent.AgentPermission;
import com.guilin.tourism.service.agent.AgentPromptService;
import com.guilin.tourism.service.agent.AgentToolRegistry;
import com.guilin.tourism.service.agent.llm.LlmClientRouter;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 管理端业务智能体接口。
 *
 * <pre>
 * POST /api/v1/agent/chat              与智能体对话（权限由登录态判定）
 * POST /api/v1/agent/confirm           高危操作二次确认
 * GET  /api/v1/agent/tools             当前账号可用的能力清单
 * GET  /api/v1/agent/sessions          会话列表
 * GET  /api/v1/agent/sessions/{no}     某次会话的消息记录
 * GET  /api/v1/agent/audit             智能体调用审计（含被拦截记录）
 * GET  /api/v1/agent/prompts           查看两套提示词
 * POST /api/v1/agent/prompts           修改提示词（system:manage）
 * GET  /api/v1/agent/status            大模型接入状态
 * </pre>
 *
 * <p>注意：智能体的权限等级 {@link AgentPermission} 由服务端根据 JWT 里的角色与权限点推导，
 * 客户端传什么角色参数都不会被采信。</p>
 */
@RestController
@RequestMapping("/api/v1/agent")
public class AgentController {

    /** 流式回答用的守护线程池：不阻塞 Tomcat 工作线程 */
    private static final ExecutorService STREAM_POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "agent-sse");
        t.setDaemon(true);
        return t;
    });

    private final AgentOrchestrator orchestrator;
    private final AgentToolRegistry registry;
    private final AgentPromptService promptService;
    private final LlmClientRouter llmRouter;
    private final AgentSessionMapper sessionMapper;
    private final AgentMessageMapper messageMapper;
    private final AgentAuditLogMapper auditMapper;
    private final com.guilin.tourism.domain.mapper.system.SysConfigMapper configMapper;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    private final com.guilin.tourism.service.agent.llm.AgentLlmConfigService llmConfigService;
    private final com.guilin.tourism.service.agent.llm.OpenAiCompatLlmClient llmClient;

    public AgentController(AgentOrchestrator orchestrator, AgentToolRegistry registry,
                           AgentPromptService promptService, LlmClientRouter llmRouter,
                           AgentSessionMapper sessionMapper, AgentMessageMapper messageMapper,
                           AgentAuditLogMapper auditMapper,
                           com.guilin.tourism.domain.mapper.system.SysConfigMapper configMapper,
                           com.fasterxml.jackson.databind.ObjectMapper objectMapper,
                           com.guilin.tourism.service.agent.llm.AgentLlmConfigService llmConfigService,
                           com.guilin.tourism.service.agent.llm.OpenAiCompatLlmClient llmClient) {
        this.orchestrator = orchestrator;
        this.registry = registry;
        this.promptService = promptService;
        this.llmRouter = llmRouter;
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.auditMapper = auditMapper;
        this.configMapper = configMapper;
        this.objectMapper = objectMapper;
        this.llmConfigService = llmConfigService;
        this.llmClient = llmClient;
    }

    /** 与智能体对话：请求体 {sessionNo, message} */
    @PostMapping("/chat")
    public Result<AgentOrchestrator.ChatResponse> chat(@RequestBody Map<String, Object> body) {
        return Result.ok(orchestrator.chat(command(SecurityUtils.require(), body)));
    }

    /**
     * 流式对话（SSE）：先推送真实的执行阶段，再逐段推送回答。
     *
     * <p>事件类型：step（阶段与明细）/ answer（回答片段）/ done（完整结果，与 /chat 结构一致）/ error。</p>
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@RequestBody Map<String, Object> body) {
        LoginUser user = SecurityUtils.require();
        AgentOrchestrator.ChatCommand command = command(user, body);
        SseEmitter emitter = new SseEmitter(120_000L);
        STREAM_POOL.execute(() -> {
            try {
                AgentOrchestrator.ChatResponse response = orchestrator.chat(command,
                        (step, detail) -> sendEvent(emitter, "step",
                                Map.of("step", step, "detail", detail == null ? "" : detail)));
                String answer = response.answer() == null ? "" : response.answer();
                int chunk = 22;
                for (int i = 0; i < answer.length(); i += chunk) {
                    sendEvent(emitter, "answer",
                            Map.of("content", answer.substring(i, Math.min(answer.length(), i + chunk))));
                    Thread.sleep(26);
                }
                sendEvent(emitter, "done", response);
                emitter.complete();
            } catch (Exception e) {
                sendEvent(emitter, "error", Map.of("message", String.valueOf(e.getMessage())));
                emitter.complete();
            }
        });
        return emitter;
    }

    /**
     * 一键执行洞察简报里的建议动作：请求体 {code, params}
     * 只允许注册表里的高危工具（当前为发布公告 / 新增景点），并复用同一套权限与审计。
     */
    @PostMapping("/quick-action")
    public Result<AgentOrchestrator.ChatResponse> quickAction(@RequestBody Map<String, Object> body) {
        LoginUser user = SecurityUtils.require();
        @SuppressWarnings("unchecked")
        Map<String, Object> params = body.get("params") instanceof Map
                ? (Map<String, Object>) body.get("params") : Map.of();
        AgentOrchestrator.ChatResponse response = orchestrator.executeQuickAction(
                str(body.get("code")), params, command(user, body));
        return Result.ok("已执行并记入审计", response);
    }

    private void sendEvent(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
        } catch (Exception ignored) {
            // 浏览器已断开时忽略
        }
    }

    private AgentOrchestrator.ChatCommand command(LoginUser user, Map<String, Object> body) {
        return new AgentOrchestrator.ChatCommand(
                str(body.get("sessionNo")),
                str(body.get("message")),
                user.getUserId(),
                AgentPermission.from(user),
                "ADMIN",
                user.getNickname() == null ? user.getUsername() : user.getNickname(),
                user.getRoleName(),
                scopeText(user),
                null,
                user.getSpotId(),
                dbl(body.get("lat")),
                dbl(body.get("lng")));
    }

    /** 前端定位参数：拿不到或格式不对都按「没有坐标」处理，不阻断对话 */
    private static Double dbl(Object value) {
        if (value == null) {
            return null;
        }
        try {
            double parsed = Double.parseDouble(String.valueOf(value));
            return Double.isFinite(parsed) ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** 高危操作确认：请求体 {sessionNo, approved} */
    @PostMapping("/confirm")
    public Result<AgentOrchestrator.ChatResponse> confirm(@RequestBody Map<String, Object> body) {
        LoginUser user = SecurityUtils.require();
        String sessionNo = str(body.get("sessionNo"));
        if (sessionNo == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "缺少会话编号");
        }
        boolean approved = body.get("approved") == null
                || Boolean.parseBoolean(String.valueOf(body.get("approved")));
        return Result.ok(orchestrator.confirm(sessionNo, approved, user.getUserId(), AgentPermission.from(user)));
    }

    @GetMapping("/tools")
    public Result<List<Map<String, Object>>> tools() {
        LoginUser user = SecurityUtils.require();
        return Result.ok(toolViews(AgentPermission.from(user)));
    }

    @GetMapping("/sessions")
    public Result<PageResult<AgentSession>> sessions(@RequestParam(defaultValue = "1") long page,
                                                     @RequestParam(defaultValue = "10") long size) {
        LoginUser user = SecurityUtils.require();
        boolean all = AgentPermission.from(user) == AgentPermission.ADMIN;
        Page<AgentSession> result = sessionMapper.selectPage(new Page<>(page, size),
                Wrappers.<AgentSession>lambdaQuery()
                        .eq(!all, AgentSession::getUserId, user.getUserId())
                        .orderByDesc(AgentSession::getId));
        return Result.ok(PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(),
                result.getRecords()));
    }

    @GetMapping("/sessions/{sessionNo}")
    public Result<Map<String, Object>> sessionDetail(@PathVariable String sessionNo) {
        AgentSession session = sessionMapper.selectOne(Wrappers.<AgentSession>lambdaQuery()
                .eq(AgentSession::getSessionNo, sessionNo).last("LIMIT 1"));
        if (session == null) {
            throw new BizException(ResultCode.NOT_FOUND, "会话不存在");
        }
        List<AgentMessage> messages = messageMapper.selectList(Wrappers.<AgentMessage>lambdaQuery()
                .eq(AgentMessage::getSessionId, session.getId())
                .orderByAsc(AgentMessage::getId));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("session", session);
        data.put("messages", messages);
        return Result.ok(data);
    }

    @GetMapping("/audit")
    public Result<PageResult<AgentAuditLog>> audit(@RequestParam(required = false) Integer allowed,
                                                   @RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size) {
        Page<AgentAuditLog> result = auditMapper.selectPage(new Page<>(page, size),
                Wrappers.<AgentAuditLog>lambdaQuery()
                        .eq(allowed != null, AgentAuditLog::getAllowed, allowed)
                        .orderByDesc(AgentAuditLog::getId));
        return Result.ok(PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(),
                result.getRecords()));
    }

    @GetMapping("/prompts")
    public Result<Map<String, Object>> prompts() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("visitor", promptService.defaultTemplate(AgentPermission.VISITOR));
        data.put("admin", promptService.defaultTemplate(AgentPermission.ADMIN));
        data.put("visitorOverride", overrideOf(AgentPromptService.KEY_VISITOR));
        data.put("adminOverride", overrideOf(AgentPromptService.KEY_ADMIN));
        return Result.ok(data);
    }

    @PostMapping("/prompts")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<Void> savePrompt(@RequestBody Map<String, Object> body) {
        String target = str(body.get("target"));
        String content = str(body.get("content"));
        if (target == null || content == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "请指定提示词类型与内容");
        }
        String key = "visitor".equalsIgnoreCase(target) ? AgentPromptService.KEY_VISITOR
                : AgentPromptService.KEY_ADMIN;
        com.guilin.tourism.domain.entity.system.SysConfig exist =
                configMapper.selectOne(Wrappers.<com.guilin.tourism.domain.entity.system.SysConfig>lambdaQuery()
                        .eq(com.guilin.tourism.domain.entity.system.SysConfig::getConfigKey, key)
                        .last("LIMIT 1"));
        com.guilin.tourism.domain.entity.system.SysConfig config =
                exist == null ? new com.guilin.tourism.domain.entity.system.SysConfig() : exist;
        config.setConfigKey(key);
        config.setConfigValue(content);
        config.setConfigGroup("agent");
        config.setConfigName("visitor".equalsIgnoreCase(target) ? "智能体提示词（游客版）" : "智能体提示词（管理员版）");
        config.setRemark("管理端可编辑；内置的安全红线始终生效");
        if (exist == null) {
            configMapper.insert(config);
        } else {
            configMapper.updateById(config);
        }
        return Result.ok("提示词已保存，下一次对话立即生效", null);
    }

    /** 读取当前大模型接入配置（API Key 做掩码，不返回明文） */
    @GetMapping("/llm-config")
    public Result<Map<String, Object>> llmConfig() {
        SecurityUtils.require();
        Map<String, Object> data = llmConfigService.statusView();
        List<Map<String, Object>> presets = new ArrayList<>();
        for (com.guilin.tourism.service.agent.llm.AgentLlmConfigService.Preset p
                : llmConfigService.presets()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", p.code());
            item.put("name", p.name());
            item.put("baseUrl", p.baseUrl());
            item.put("model", p.model());
            item.put("needsKey", p.needsKey());
            item.put("cost", p.cost());
            item.put("applyUrl", p.applyUrl());
            item.put("note", p.note());
            presets.add(item);
        }
        data.put("presets", presets);
        return Result.ok(data);
    }

    /**
     * 保存在线配置：请求体 {provider, baseUrl, model, apiKey, enabled}
     * apiKey 留空表示沿用已保存的 Key；传 "-" 表示清除 Key。
     */
    @PostMapping("/llm-config")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<Map<String, Object>> saveLlmConfig(@RequestBody Map<String, Object> body) {
        LoginUser user = SecurityUtils.require();
        boolean enabled = body.get("enabled") == null
                || Boolean.parseBoolean(String.valueOf(body.get("enabled")));
        llmConfigService.save(str(body.get("provider")), str(body.get("baseUrl")),
                str(body.get("model")), body.get("apiKey") == null ? null : String.valueOf(body.get("apiKey")),
                enabled, user.getUserId());
        Map<String, Object> data = llmConfigService.statusView();
        String hint = llmConfigService.current().callable()
                ? "配置已生效，可以直接对话测试"
                : "配置已保存，但当前还不可调用（" + llmConfigService.current().source() + "）";
        data.put("hint", hint);
        return Result.ok(hint, data);
    }

    /** 连通性测试：真的发一次请求给模型，返回成功与否、耗时和模型回话 */
    @PostMapping("/llm-config/test")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<com.guilin.tourism.service.agent.llm.OpenAiCompatLlmClient.TestResult> testLlmConfig() {
        SecurityUtils.require();
        return Result.ok(llmClient.testConnection());
    }

    /** 大模型接入状态：给答辩现场展示「现在是本地兜底还是真在调大模型」 */
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        LoginUser user = SecurityUtils.require();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("activeProvider", llmRouter.activeProvider());
        data.put("remoteEnabled", llmRouter.remoteEnabled());
        data.put("provider", llmRouter.providerName());
        data.put("model", llmRouter.modelName());
        data.put("permission", AgentPermission.from(user).name());
        data.put("tools", toolViews(AgentPermission.from(user)).size());
        return Result.ok(data);
    }

    private List<Map<String, Object>> toolViews(AgentPermission permission) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (AgentToolRegistry.Tool tool : registry.listFor(permission)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", tool.code());
            item.put("name", tool.name());
            item.put("description", tool.description());
            item.put("permission", tool.permission().name());
            item.put("highRisk", tool.highRisk());
            item.put("sample", tool.sample());
            list.add(item);
        }
        return list;
    }

    private String overrideOf(String key) {
        var config = configMapper.selectOne(Wrappers.<com.guilin.tourism.domain.entity.system.SysConfig>lambdaQuery()
                .eq(com.guilin.tourism.domain.entity.system.SysConfig::getConfigKey, key).last("LIMIT 1"));
        return config == null ? null : config.getConfigValue();
    }

    private String scopeText(LoginUser user) {
        Integer scope = user.getDataScope();
        if (scope == null) {
            return "未知";
        }
        return switch (scope) {
            case 1 -> "全平台";
            case 2 -> "本景区：" + (user.getSpotName() == null ? "" : user.getSpotName());
            case 3 -> "本店铺";
            default -> "仅本人";
        };
    }

    private static String str(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }
}