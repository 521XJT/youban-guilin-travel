package com.guilin.tourism.service.agent.llm;

/**
 * 大模型客户端抽象。
 *
 * <p>抽象出接口是为了让业务代码与具体厂商解耦：比赛申报写华为云时把 provider 换成
 * huaweicloud 即可，本地调试用 deepseek，没网时自动降级到 local-template。</p>
 */
public interface LlmClient {

    /** 提供方标识：local-template / deepseek / huaweicloud / openai-compatible */
    String provider();

    String model();

    /** 是否远程调用（本地模板客户端返回 false） */
    boolean remote();

    /** 当前是否可用（远程客户端需要配置 api-key） */
    boolean available();

    LlmReply chat(LlmRequest request);

    /**
     * @param systemPrompt 系统提示词（角色设定 + 安全红线 + 能力清单）
     * @param userPrompt   用户问题 + 平台取数结果
     * @param toolCode     命中的工具编码，本地模板客户端据此选择回答骨架
     * @param intentCode   意图编码
     * @param dataText     取数结果的文本化内容（防幻觉校验也基于它）
     */
    record LlmRequest(String systemPrompt, String userPrompt, String toolCode, String intentCode, String dataText) {
    }

    record LlmReply(String content, String provider, String model, long latencyMs,
                    boolean fallback, String fallbackReason) {
    }
}