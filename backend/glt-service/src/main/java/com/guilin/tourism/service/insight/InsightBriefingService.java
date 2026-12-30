package com.guilin.tourism.service.insight;

import com.guilin.tourism.service.agent.AnswerGroundingChecker;
import com.guilin.tourism.service.agent.llm.LlmClient;
import com.guilin.tourism.service.agent.llm.LlmClientRouter;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * 把规则采集到的洞察，组织成一段「今日简报」。
 *
 * <p>数字全部来自规则引擎，大模型只做表达：即使没接模型，也有稳定的规则版简报；
 * 接了模型则由它润色，并在润色后做一次防幻觉校验——编造的数字会被标记。</p>
 */
@Service
public class InsightBriefingService {

    private final InsightService insightService;
    private final LlmClientRouter llmRouter;
    private final AnswerGroundingChecker groundingChecker;

    public InsightBriefingService(InsightService insightService, LlmClientRouter llmRouter,
                                  AnswerGroundingChecker groundingChecker) {
        this.insightService = insightService;
        this.llmRouter = llmRouter;
        this.groundingChecker = groundingChecker;
    }

    public InsightService.Briefing briefing() {
        List<InsightService.Insight> items = insightService.collect();
        int danger = (int) items.stream().filter(i -> "danger".equals(i.level())).count();
        int warn = (int) items.stream().filter(i -> "warn".equals(i.level())).count();

        String summary = ruleSummary(items);
        String provider = "rule-engine";

        if (llmRouter.remoteEnabled() && !items.isEmpty()) {
            String polished = polish(items, summary);
            if (polished != null) {
                // 润色后仍然校验数字来源，防止模型添油加醋
                AnswerGroundingChecker.Grounding grounding = groundingChecker.check(polished, factsText(items));
                if (grounding.grounded()) {
                    summary = polished;
                    provider = llmRouter.activeProvider();
                } else {
                    provider = "rule-engine（模型润色含未校验数字，已回退）";
                }
            }
        }
        return new InsightService.Briefing(LocalDate.now(), summary, provider, danger, warn, items);
    }

    /** 规则版简报：永远可用，不依赖任何外部服务 */
    private String ruleSummary(List<InsightService.Insight> items) {
        if (items.isEmpty()) {
            return "今日暂无需要特别关注的事项，各项指标运行平稳。";
        }
        long danger = items.stream().filter(i -> "danger".equals(i.level())).count();
        long warn = items.stream().filter(i -> "warn".equals(i.level())).count();
        StringBuilder sb = new StringBuilder();
        if (danger > 0) {
            sb.append("有 ").append(danger).append(" 项需要立即处理：");
        } else if (warn > 0) {
            sb.append("有 ").append(warn).append(" 项建议关注：");
        } else {
            sb.append("今日整体平稳。重点情况：");
        }
        List<String> titles = items.stream()
                .filter(i -> !"info".equals(i.level()))
                .limit(3).map(InsightService.Insight::title).toList();
        if (titles.isEmpty()) {
            titles = items.stream().limit(3).map(InsightService.Insight::title).toList();
        }
        sb.append(String.join("；", titles)).append("。");
        return sb.toString();
    }

    /** 交给大模型润色：只允许改写表达，不允许引入新数字 */
    private String polish(List<InsightService.Insight> items, String ruleSummary) {
        String system = """
                你是桂林智慧旅游服务平台的运营助理，负责把系统检测到的事实写成一段简短的今日简报。
                要求：
                1. 只能使用给定事实里的数字与结论，绝对不要新增任何数字、景点名或结论；
                2. 按「需要立即处理 → 建议关注 → 整体情况」的顺序，2～3 句话，不超过 120 字；
                3. 语气像同事汇报，直接给结论，不要罗列条目，不要寒暄。
                """;
        String user = "平台事实：\n" + factsText(items) + "\n\n规则版简报（可参考表达）：" + ruleSummary;
        LlmClient.LlmReply reply = llmRouter.chat(new LlmClient.LlmRequest(system, user, "insight.briefing", null, factsText(items)));
        if (reply.fallback() || reply.content() == null || reply.content().isBlank()) {
            return null;
        }
        return reply.content().trim();
    }

    private String factsText(List<InsightService.Insight> items) {
        StringBuilder sb = new StringBuilder();
        for (InsightService.Insight i : items) {
            sb.append("· [").append(i.level()).append("] ").append(i.title())
                    .append("：").append(i.detail()).append('\n');
        }
        return sb.toString();
    }
}