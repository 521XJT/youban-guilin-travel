package com.guilin.tourism.service.agent;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 回答落地校验（防幻觉）。
 *
 * <p>思路很朴素但有效：<b>回答里出现的每个关键数字，都必须在平台取数结果里出现过</b>。
 * 大模型一旦编出「门票 999 元」这种数据里没有的价格，就会被抓出来，
 * 接口会把 grounded=false 与可疑数字一并返回，前端给出「该回答可能存在模型推测内容」的提示。</p>
 */
@Component
public class AnswerGroundingChecker {

    /** 关注两类数字：两位以上的数字，以及带单位的单数字（价格、天数、人数） */
    private static final Pattern NUMBERS = Pattern.compile(
            "\\d{2,}(?:\\.\\d+)?|\\d(?:\\.\\d+)?(?=\\s*(?:元|天|人|小时|公里|km|米|万))");

    /** 这些数字属于通用量词/时间，不算业务数据，避免误报 */
    private static final Set<String> WHITELIST = Set.of("2024", "2025", "2026", "2027", "100");

    public record Grounding(boolean grounded, List<String> suspiciousNumbers, String message) {
    }

    public Grounding check(String answer, String dataText) {
        if (answer == null || answer.isBlank()) {
            return new Grounding(false, List.of(), "回答为空");
        }
        if (dataText == null || dataText.isBlank()) {
            // 没有任何取数结果时，回答里不应出现具体业务数字
            List<String> found = new ArrayList<>();
            Matcher m = NUMBERS.matcher(answer);
            while (m.find()) {
                found.add(m.group());
            }
            return found.isEmpty()
                    ? new Grounding(true, List.of(), "无数据场景下未出现具体数字")
                    : new Grounding(false, found, "未取到数据，但回答包含具体数字，可能是模型推测");
        }

        Set<String> suspicious = new LinkedHashSet<>();
        Matcher m = NUMBERS.matcher(answer);
        while (m.find()) {
            String num = m.group();
            if (WHITELIST.contains(num)) {
                continue;
            }
            if (!dataText.contains(num)) {
                // 容错：数值等价写法（1500 与 1500.00）视为命中
                if (!containsEquivalent(dataText, num)) {
                    suspicious.add(num);
                }
            }
        }
        if (suspicious.isEmpty()) {
            return new Grounding(true, List.of(), "回答中的关键数字均来自平台数据");
        }
        return new Grounding(false, new ArrayList<>(suspicious),
                "以下数字未在平台数据中出现，可能是模型推测：" + String.join("、", suspicious));
    }

    private boolean containsEquivalent(String dataText, String num) {
        try {
            double value = Double.parseDouble(num);
            if (value == Math.floor(value)) {
                long lv = (long) value;
                return dataText.contains(String.valueOf(lv))
                        || dataText.contains(lv + ".0")
                        || dataText.contains(String.format("%,d", lv));
            }
        } catch (NumberFormatException ignored) {
            // 解析失败按不命中处理
        }
        return false;
    }
}