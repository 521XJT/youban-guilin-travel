package com.guilin.tourism.service.agent.llm;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.system.SysConfig;
import com.guilin.tourism.domain.mapper.system.SysConfigMapper;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 大模型接入配置（可热切换）。
 *
 * <p>配置优先级：<b>启动参数 / 环境变量 &gt; 管理端在线配置（sys_config）&gt; 服务商预设默认值</b>。
 * 也就是说，管理员可以在「AI 智能体 → 模型接入」页里直接粘贴 API Key 并保存，
 * 立刻生效，不需要重启后端。</p>
 *
 * <p>预设里优先收录了国内可直接注册使用的<b>免费</b>模型（智谱 GLM-4-Flash、硅基流动、讯飞星火 Lite、
 * 本地 Ollama），没有 Key 也能用本地模板兜底，保证比赛现场断网也能演示。</p>
 */
@Service
public class AgentLlmConfigService {

    public static final String KEY_PROVIDER = "agent.llm.provider";
    public static final String KEY_BASE_URL = "agent.llm.base-url";
    public static final String KEY_MODEL = "agent.llm.model";
    public static final String KEY_API_KEY = "agent.llm.api-key";
    public static final String KEY_ENABLED = "agent.llm.enabled";

    /** 服务商预设：code / 名称 / 默认地址 / 默认模型 / 是否需要 Key / 费用说明 / 申请地址 / 备注 */
    public record Preset(String code, String name, String baseUrl, String model, boolean needsKey,
                         String cost, String applyUrl, String note) {
    }

    /** 本地模板：不调用外部模型，答案全部由平台数据拼装 */
    private static final Preset LOCAL_PRESET = new Preset("local", "本地模板（不调用大模型）", "", "",
            false, "完全免费·离线", "", "使用内置模板回答，答案 100% 来自平台数据库，不需要联网与 Key");

    private static final List<Preset> PRESETS = List.of(
            new Preset("zhipu", "智谱 GLM-4-Flash（推荐）", "https://open.bigmodel.cn/api/paas/v4", "glm-4-flash",
                    true, "完全免费", "https://open.bigmodel.cn/",
                    "注册后在「API Keys」页新建密钥，GLM-4-Flash 模型永久免费，国内直连无需代理"),
            new Preset("siliconflow", "硅基流动 SiliconFlow", "https://api.siliconflow.cn/v1",
                    "Qwen/Qwen2.5-7B-Instruct", true, "含免费模型", "https://cloud.siliconflow.cn/",
                    "新用户赠送额度，Qwen2.5-7B 等小模型可免费调用"),
            new Preset("spark", "讯飞星火 Lite", "https://spark-api-open.xf-yun.com/v1", "lite",
                    true, "免费", "https://console.xfyun.cn/",
                    "星火 Lite 免费，控制台取 APIKey 作为 Bearer Token"),
            new Preset("ollama", "Ollama 本地模型", "http://127.0.0.1:11434/v1", "qwen2.5:7b",
                    false, "完全免费·离线", "https://ollama.com/download",
                    "本机装 Ollama 后执行 ollama pull qwen2.5:7b，不需要任何 Key，断网也能用"),
            new Preset("dashscope", "通义千问（阿里云百炼）", "https://dashscope.aliyuncs.com/compatible-mode/v1",
                    "qwen-turbo", true, "有免费额度", "https://bailian.console.aliyun.com/",
                    "新用户有免费额度，qwen-turbo 便宜且快"),
            new Preset("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat",
                    true, "低价付费", "https://platform.deepseek.com/",
                    "效果好、价格低，注册需充值"),
            new Preset("huaweicloud", "华为云 ModelArts（比赛申报）", "https://api.modelarts-maas.com/v1",
                    "deepseek-v3", true, "按量计费", "https://console.huaweicloud.com/",
                    "大创/竞赛申报写华为云时选这个，填华为云 MaaS 的服务地址与密钥"),
            new Preset("openai-compatible", "自定义 OpenAI 兼容服务", "", "", true, "自定义", "",
                    "任何兼容 /chat/completions 的服务都可以，自己填地址与模型名")
    );

    /** 解析后的配置 */
    public record LlmConfig(String provider, String providerName, String baseUrl, String model,
                            String apiKey, boolean enabled, boolean needsKey, String source) {

        public boolean hasApiKey() {
            return apiKey != null && !apiKey.isBlank();
        }

        /** 是否具备调用远程大模型的条件 */
        public boolean callable() {
            return enabled && !isLocal() && baseUrl != null && !baseUrl.isBlank()
                    && (!needsKey || hasApiKey());
        }

        public boolean isLocal() {
            return provider == null || provider.isBlank()
                    || "local".equalsIgnoreCase(provider) || "local-template".equalsIgnoreCase(provider);
        }

        public String maskedKey() {
            if (!hasApiKey()) {
                return "";
            }
            String key = apiKey.trim();
            if (key.length() <= 8) {
                return "****";
            }
            return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
        }
    }

    private final SysConfigMapper configMapper;
    private volatile LlmConfig cache;

    public AgentLlmConfigService(SysConfigMapper configMapper) {
        this.configMapper = configMapper;
    }

    /** 当前生效配置（带内存缓存，改配置时主动失效） */
    public LlmConfig current() {
        LlmConfig local = cache;
        if (local == null) {
            synchronized (this) {
                if (cache == null) {
                    cache = load();
                }
                local = cache;
            }
        }
        return local;
    }

    public void invalidate() {
        cache = null;
    }

    public List<Preset> presets() {
        return PRESETS;
    }

    /** 按编码找预设；local / 未知编码统一回落到本地模板，避免误显示成别的服务商 */
    public Preset preset(String code) {
        if (code == null || code.isBlank()
                || "local".equalsIgnoreCase(code) || "local-template".equalsIgnoreCase(code)) {
            return LOCAL_PRESET;
        }
        return PRESETS.stream().filter(p -> p.code().equalsIgnoreCase(code)).findFirst()
                .orElse(LOCAL_PRESET);
    }

    /**
     * 管理端保存配置。apiKey 传空字符串表示「不修改原 Key」，传 "-" 表示清除 Key。
     */
    public LlmConfig save(String provider, String baseUrl, String model, String apiKey,
                          boolean enabled, Long updatedBy) {
        Preset preset = preset(provider);
        String resolvedProvider = provider == null || provider.isBlank() ? preset.code() : provider;
        String resolvedBaseUrl = blankToNull(baseUrl) != null ? baseUrl.trim()
                : blankToNull(preset.baseUrl());
        String resolvedModel = blankToNull(model) != null ? model.trim() : blankToNull(preset.model());

        String keyToStore = null;
        if (apiKey != null && !apiKey.isBlank()) {
            keyToStore = "-".equals(apiKey.trim()) ? "" : apiKey.trim();
        }

        put(KEY_PROVIDER, resolvedProvider, updatedBy);
        put(KEY_BASE_URL, resolvedBaseUrl == null ? "" : resolvedBaseUrl, updatedBy);
        put(KEY_MODEL, resolvedModel == null ? "" : resolvedModel, updatedBy);
        put(KEY_ENABLED, enabled ? "true" : "false", updatedBy);
        if (keyToStore != null) {
            put(KEY_API_KEY, keyToStore, updatedBy);
        }
        invalidate();
        return current();
    }

    /** 关闭远程大模型，回到本地模板（离线演示） */
    public LlmConfig disable(Long updatedBy) {
        put(KEY_ENABLED, "false", updatedBy);
        invalidate();
        return current();
    }

    private LlmConfig load() {
        String provider = resolve("glt.agent.llm.provider", "GLT_AGENT_LLM_PROVIDER", KEY_PROVIDER, "local");
        Preset preset = preset(provider);
        String baseUrl = resolve("glt.agent.llm.base-url", "GLT_AGENT_LLM_BASE_URL", KEY_BASE_URL, preset.baseUrl());
        String model = resolve("glt.agent.llm.model", "GLT_AGENT_LLM_MODEL", KEY_MODEL, preset.model());
        String apiKey = resolve("glt.agent.llm.api-key", "GLT_AGENT_API_KEY", KEY_API_KEY, "");
        String enabledRaw = resolve("glt.agent.llm.enabled", "GLT_AGENT_LLM_ENABLED", KEY_ENABLED, "true");
        boolean enabled = !"false".equalsIgnoreCase(enabledRaw);

        String source;
        if (fromEnv("GLT_AGENT_LLM_PROVIDER", "glt.agent.llm.provider") != null
                || fromEnv("GLT_AGENT_API_KEY", "glt.agent.llm.api-key") != null) {
            source = "启动参数/环境变量";
        } else if (dbValue(KEY_PROVIDER) != null || dbValue(KEY_API_KEY) != null) {
            source = "管理端在线配置";
        } else {
            source = "内置默认（本地模板）";
        }

        // 没填 base-url 时回落到预设地址，避免用户只选了服务商却忘了填地址
        if ((baseUrl == null || baseUrl.isBlank()) && preset.baseUrl() != null && !preset.baseUrl().isBlank()) {
            baseUrl = preset.baseUrl();
        }
        if (model == null || model.isBlank()) {
            model = preset.model();
        }
        return new LlmConfig(normalizeProvider(provider), preset.name(), baseUrl, model, apiKey,
                enabled, preset.needsKey(), source);
    }

    private String normalizeProvider(String provider) {
        if (provider == null || provider.isBlank()) {
            return "local";
        }
        // 兼容旧配置里写的 qwen，统一映射到通义千问预设
        return "qwen".equalsIgnoreCase(provider) ? "dashscope" : provider;
    }

    private String resolve(String sysProperty, String envName, String configKey, String fallback) {
        String value = fromEnv(envName, sysProperty);
        if (value != null) {
            return value;
        }
        String db = dbValue(configKey);
        if (db != null) {
            return db;
        }
        return fallback;
    }

    /** 读 JVM 参数与环境变量，没设置时返回 null（空字符串也算「已设置」用于关闭开关） */
    private String fromEnv(String envName, String sysProperty) {
        String value = System.getProperty(sysProperty);
        if (value == null) {
            value = System.getenv(envName);
        }
        return value;
    }

    private String dbValue(String key) {
        try {
            SysConfig config = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                    .eq(SysConfig::getConfigKey, key).last("LIMIT 1"));
            return config == null ? null : config.getConfigValue();
        } catch (Exception e) {
            // 读配置失败不影响主流程，按未配置处理
            return null;
        }
    }

    private void put(String key, String value, Long updatedBy) {
        SysConfig exist = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, key).last("LIMIT 1"));
        SysConfig config = exist == null ? new SysConfig() : exist;
        config.setConfigKey(key);
        config.setConfigValue(value);
        config.setConfigGroup("agent");
        config.setConfigName("智能体大模型配置");
        config.setRemark("管理端「AI 智能体 → 模型接入」维护；启动参数/环境变量优先级更高");
        if (exist == null) {
            configMapper.insert(config);
        } else {
            configMapper.updateById(config);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /** 给前端的状态概览（不含明文 Key） */
    public Map<String, Object> statusView() {
        LlmConfig config = current();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("provider", config.provider());
        data.put("providerName", config.providerName());
        data.put("baseUrl", config.baseUrl());
        data.put("model", config.model());
        data.put("hasApiKey", config.hasApiKey());
        data.put("apiKeyMasked", config.maskedKey());
        data.put("enabled", config.enabled());
        data.put("needsKey", config.needsKey());
        data.put("callable", config.callable());
        data.put("source", config.source());
        return data;
    }
}