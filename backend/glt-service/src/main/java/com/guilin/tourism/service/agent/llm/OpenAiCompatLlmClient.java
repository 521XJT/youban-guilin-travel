package com.guilin.tourism.service.agent.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容协议的大模型客户端。
 *
 * <p>智谱 GLM、硅基流动、讯飞星火、通义千问、DeepSeek、华为云 MaaS、本地 Ollama
 * 都提供 OpenAI 兼容的 {@code POST /chat/completions} 接口，所以一个实现就能覆盖这些厂商，
 * 通过 {@link AgentLlmConfigService} 切换即可，<b>不用改代码也不用重启</b>。</p>
 *
 * <p>配置来源见 {@link AgentLlmConfigService}：启动参数/环境变量 &gt; 管理端在线配置 &gt; 预设默认值。
 * API Key 不会被日志输出，接口返回时也做掩码处理。</p>
 */
@Component
public class OpenAiCompatLlmClient implements LlmClient {

    private final ObjectMapper objectMapper;
    private final AgentLlmConfigService configService;
    private final HttpClient httpClient;

    @Value("${glt.agent.llm.timeout-seconds:25}")
    private int timeoutSeconds;

    @Value("${glt.agent.llm.temperature:0.3}")
    private double temperature;

    public OpenAiCompatLlmClient(ObjectMapper objectMapper, AgentLlmConfigService configService) {
        this.objectMapper = objectMapper;
        this.configService = configService;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .build();
    }

    @Override
    public String provider() {
        AgentLlmConfigService.LlmConfig config = configService.current();
        return config.isLocal() ? "local" : config.provider();
    }

    @Override
    public String model() {
        String model = configService.current().model();
        return model == null || model.isBlank() ? "unknown" : model;
    }

    @Override
    public boolean remote() {
        return true;
    }

    /** 只有配置齐全且开关打开时才算可用，否则编排器自动降级到本地模板 */
    @Override
    public boolean available() {
        return configService.current().callable();
    }

    @Override
    public LlmReply chat(LlmRequest request) {
        long start = System.currentTimeMillis();
        AgentLlmConfigService.LlmConfig config = configService.current();
        if (!config.callable()) {
            return new LlmReply(null, provider(), model(), 0, true, unavailableReason(config));
        }
        try {
            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content", request.systemPrompt()));
            messages.add(Map.of("role", "user", "content", request.userPrompt()));

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", config.model());
            body.put("messages", messages);
            body.put("temperature", temperature);
            body.put("stream", false);

            String url = normalizeBaseUrl(config.baseUrl()) + "/chat/completions";
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(Math.max(5, timeoutSeconds)))
                    .header("Content-Type", "application/json");
            if (config.hasApiKey()) {
                builder.header("Authorization", "Bearer " + config.apiKey().trim());
            }
            HttpRequest httpRequest = builder
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(httpRequest,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long cost = System.currentTimeMillis() - start;
            if (response.statusCode() != 200) {
                String reason = "大模型返回 HTTP " + response.statusCode() + describeError(response.body());
                return new LlmReply(null, provider(), model(), cost, true, reason);
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.asText().isBlank()) {
                return new LlmReply(null, provider(), model(), cost, true, "大模型返回内容为空");
            }
            return new LlmReply(content.asText().trim(), provider(), model(), cost, false, null);
        } catch (Exception e) {
            return new LlmReply(null, provider(), model(), System.currentTimeMillis() - start, true,
                    "调用大模型失败：" + e.getClass().getSimpleName() + " " + rootMessage(e));
        }
    }

    /** 连通性测试：用一句极简提问走完整链路，供管理端「测试连接」按钮使用 */
    public TestResult testConnection() {
        AgentLlmConfigService.LlmConfig config = configService.current();
        if (config.isLocal()) {
            return new TestResult(false, "当前为本地模板模式，未启用远程大模型", provider(), model(), 0, null);
        }
        if (!config.callable()) {
            return new TestResult(false, unavailableReason(config), provider(), model(), 0, null);
        }
        long start = System.currentTimeMillis();
        LlmReply reply = chat(new LlmRequest(
                "你是连通性测试助手，只回复简短内容。",
                "请只回复四个字：连接成功", null, null, null));
        long cost = System.currentTimeMillis() - start;
        if (reply.fallback()) {
            return new TestResult(false, reply.fallbackReason(), provider(), model(), cost, null);
        }
        return new TestResult(true, "连接成功", provider(), model(), cost, reply.content());
    }

    public record TestResult(boolean ok, String message, String provider, String model,
                             long latencyMs, String reply) {
    }

    private String unavailableReason(AgentLlmConfigService.LlmConfig config) {
        if (!config.enabled()) {
            return "远程大模型已关闭（当前使用本地模板）";
        }
        if (config.baseUrl() == null || config.baseUrl().isBlank()) {
            return "未配置服务地址 base-url";
        }
        if (config.needsKey() && !config.hasApiKey()) {
            return "未配置 API Key，请在「AI 智能体 → 模型接入」里填写";
        }
        return "配置不完整";
    }

    private String normalizeBaseUrl(String url) {
        String value = url.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    /** 厂商返回的错误里通常带原因，截断后拼到提示里，方便管理员自己排查 */
    private String describeError(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        String text = body.length() > 180 ? body.substring(0, 180) + "…" : body;
        return "：" + text.replaceAll("\\s+", " ");
    }

    private String rootMessage(Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null ? cause.getClass().getSimpleName() : message;
    }
}