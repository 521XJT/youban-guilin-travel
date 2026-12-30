package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.service.agent.AgentOrchestrator;
import com.guilin.tourism.service.agent.AgentPermission;
import com.guilin.tourism.service.agent.AgentToolRegistry;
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

/**
 * 小程序端游客智能体接口。
 *
 * <p>关键安全设计：这个入口<b>强制把权限锁死为 VISITOR</b>。
 * 即便小程序端伪造 {@code role=ADMIN} 之类的参数，服务端也不会采信，
 * 管理类指令（订单统计、新增景点、Text2SQL）在这里一律被拦截并记入审计。</p>
 */
@RestController
@RequestMapping("/api/v1/mini/agent")
public class MiniAgentController {

    private final AgentOrchestrator orchestrator;
    private final AgentToolRegistry registry;

    public MiniAgentController(AgentOrchestrator orchestrator, AgentToolRegistry registry) {
        this.orchestrator = orchestrator;
        this.registry = registry;
    }

    /** 游客提问：请求体 {sessionNo, message, userId, personaName} */
    @PostMapping("/chat")
    public Result<AgentOrchestrator.ChatResponse> chat(@RequestBody Map<String, Object> body) {
        Long userId = body.get("userId") == null ? null
                : Long.valueOf(String.valueOf(body.get("userId")));
        AgentOrchestrator.ChatCommand command = new AgentOrchestrator.ChatCommand(
                str(body.get("sessionNo")),
                str(body.get("message")),
                userId,
                AgentPermission.VISITOR,
                "MINI",
                "小程序游客",
                "游客",
                "仅本人",
                str(body.get("personaName")),
                null,
                dbl(body.get("lat")),
                dbl(body.get("lng")));
        return Result.ok(orchestrator.chat(command));
    }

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

    @GetMapping("/tools")
    public Result<List<Map<String, Object>>> tools() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (AgentToolRegistry.Tool tool : registry.listFor(AgentPermission.VISITOR)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", tool.code());
            item.put("name", tool.name());
            item.put("description", tool.description());
            item.put("sample", tool.sample());
            list.add(item);
        }
        return Result.ok(list);
    }

    @GetMapping("/sessions/{sessionNo}")
    public Result<Map<String, Object>> session(@PathVariable String sessionNo,
                                               @RequestParam(required = false) Long userId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionNo", sessionNo);
        data.put("note", "小程序端仅返回本次会话编号；完整消息记录可在管理端智能体审计中查看");
        return Result.ok(data);
    }

    private static String str(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }
}