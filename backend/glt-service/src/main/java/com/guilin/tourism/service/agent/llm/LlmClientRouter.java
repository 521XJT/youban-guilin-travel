package com.guilin.tourism.service.agent.llm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 大模型路由器：优先用配置的远程大模型，失败自动降级到本地模板。
 *
 * <p>降级不是静默的——返回结果里带 {@code fallback=true} 与原因，
 * 管理端对话界面会明确标注「本次由本地模板兜底」，避免把兜底答案当成模型输出。</p>
 */
@Component
public class LlmClientRouter {

    private static final Logger log = LoggerFactory.getLogger(LlmClientRouter.class);

    private final OpenAiCompatLlmClient remoteClient;
    private final LocalTemplateLlmClient localClient;

    public LlmClientRouter(OpenAiCompatLlmClient remoteClient, LocalTemplateLlmClient localClient) {
        this.remoteClient = remoteClient;
        this.localClient = localClient;
    }

    public LlmClient.LlmReply chat(LlmClient.LlmRequest request) {
        if (remoteClient.available()) {
            LlmClient.LlmReply reply = remoteClient.chat(request);
            if (!reply.fallback() && reply.content() != null) {
                return reply;
            }
            log.warn("[agent] 远程大模型不可用，降级本地模板：{}", reply.fallbackReason());
            LlmClient.LlmReply local = localClient.chat(request);
            return new LlmClient.LlmReply(local.content(), local.provider(), local.model(), local.latencyMs(),
                    true, reply.fallbackReason());
        }
        return localClient.chat(request);
    }

    /** 当前生效的提供方，展示在管理端与接口返回里 */
    public String activeProvider() {
        return remoteClient.available() ? remoteClient.provider() + "/" + remoteClient.model()
                : LocalTemplateLlmClient.PROVIDER;
    }

    public boolean remoteEnabled() {
        return remoteClient.available();
    }

    public String providerName() {
        return remoteClient.provider();
    }

    public String modelName() {
        return remoteClient.model();
    }
}