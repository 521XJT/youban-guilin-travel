package com.guilin.tourism.service.agent;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 图表建议器：把 Text2SQL 的查询结果自动变成一张合适的图。
 *
 * <p>管理员问「近 7 天各景区客流」应该出折线，问「各景区订单占比」应该出饼图，
 * 问「商品销量排行」应该出条形图——这些判断用列名、数据类型和提问措辞就能做出来，
 * 不需要额外调用大模型。判断依据会一并返回，前端可以展示「为什么是折线图」。</p>
 */
@Service
public class ChartAdvisor {

    /** 图表规格：直接对应前端图表组件的入参 */
    public record ChartSpec(String type, String title, String unit, List<String> labels,
                            List<Double> values, String reason) {
    }

    private static final Pattern DATE_LIKE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern DATE_NAME = Pattern.compile("(日期|时间|月份|月|date|day|time)", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMERIC = Pattern.compile("^-?\\d+(\\.\\d+)?$");
    /** 度量列命名特征：优先画这些列 */
    private static final Pattern MEASURE_NAME = Pattern.compile(
            "(量|额|数|人次|count|amount|qty|total|sum|peak|sold)", Pattern.CASE_INSENSITIVE);

    private static final int MAX_BAR_ROWS = 12;
    private static final int MAX_PIE_ROWS = 8;

    public ChartSpec advise(List<String> columns, List<List<String>> rows, String question) {
        if (columns == null || columns.size() < 2 || rows == null || rows.isEmpty()) {
            return null;
        }
        String q = question == null ? "" : question;

        int labelIndex = -1;
        int valueIndex = -1;
        boolean dateLabel = false;

        int firstNumeric = -1;
        int measureNumeric = -1;
        for (int c = 0; c < columns.size(); c++) {
            if (isNumericColumn(rows, c)) {
                if (firstNumeric < 0) {
                    firstNumeric = c;
                }
                // 「量 / 额 / 数 / count」这类才是要画的度量，价格、库存等只是辅助列
                String name = String.valueOf(columns.get(c));
                if (measureNumeric < 0 && MEASURE_NAME.matcher(name).find()) {
                    measureNumeric = c;
                }
            } else if (labelIndex < 0) {
                labelIndex = c;
                dateLabel = DATE_NAME.matcher(String.valueOf(columns.get(c))).find()
                        || looksLikeDate(rows.get(0).get(c));
            }
        }
        valueIndex = measureNumeric >= 0 ? measureNumeric : firstNumeric;
        if (valueIndex < 0 || labelIndex < 0) {
            return null;
        }

        List<String> labels = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        for (List<String> row : rows) {
            Double v = toDouble(row.size() > valueIndex ? row.get(valueIndex) : null);
            if (v == null) {
                continue;
            }
            labels.add(row.size() > labelIndex ? String.valueOf(row.get(labelIndex)) : "");
            values.add(v);
        }
        if (values.size() < 2) {
            return null;
        }

        String type = chooseType(q, dateLabel, values);
        int limit = "pie".equals(type) ? MAX_PIE_ROWS : MAX_BAR_ROWS;
        if (labels.size() > limit) {
            labels = new ArrayList<>(labels.subList(0, limit));
            values = new ArrayList<>(values.subList(0, limit));
        }

        String valueName = String.valueOf(columns.get(valueIndex));
        String unit = guessUnit(valueName);
        String title = q.isBlank() ? valueName : (q.length() > 22 ? q.substring(0, 22) + "…" : q);
        return new ChartSpec(type, title, unit, labels, values, reason(type, dateLabel, valueName));
    }

    private String chooseType(String question, boolean dateLabel, List<Double> values) {
        if (question.contains("折线") || question.contains("趋势") || question.contains("走势")) {
            return "line";
        }
        if (question.contains("饼图") || question.contains("占比") || question.contains("比例")
                || question.contains("构成") || question.contains("分布")) {
            return "pie";
        }
        if (question.contains("柱状") || question.contains("条形") || question.contains("排行")) {
            return "bar";
        }
        if (dateLabel) {
            return "line";
        }
        // 数值本身像百分比且合计接近 100，也按占比处理
        double sum = values.stream().mapToDouble(Double::doubleValue).sum();
        if (values.size() <= MAX_PIE_ROWS && sum > 90 && sum < 110
                && values.stream().allMatch(v -> v >= 0 && v <= 100)) {
            return "pie";
        }
        return "bar";
    }

    private String reason(String type, boolean dateLabel, String valueName) {
        return switch (type) {
            case "line" -> (dateLabel ? "第一列是日期" : "问题里提到了趋势")
                    + "，按时间看变化最适合折线图，纵轴为「" + valueName + "」。";
            case "pie" -> "这类问题看的是构成与占比，用饼图能一眼看出谁占大头。";
            default -> "这类问题是横向比较大小，用条形图排序后最直观。";
        };
    }

    /** 单位从列名里推断，推断不出来就不显示单位 */
    private String guessUnit(String columnName) {
        if (columnName == null) {
            return "";
        }
        if (columnName.contains("金额") || columnName.contains("元") || columnName.contains("销售额")) {
            return "元";
        }
        if (columnName.contains("人数") || columnName.contains("人次") || columnName.contains("游客")) {
            return "人";
        }
        if (columnName.contains("占比") || columnName.contains("率") || columnName.contains("%")) {
            return "%";
        }
        if (columnName.contains("量") || columnName.contains("数") || columnName.contains("笔")
                || columnName.contains("件")) {
            return "";
        }
        return "";
    }

    private boolean isNumericColumn(List<List<String>> rows, int index) {
        int total = 0;
        int numeric = 0;
        for (List<String> row : rows) {
            if (row.size() <= index) {
                continue;
            }
            String v = row.get(index);
            if (v == null || v.isBlank()) {
                continue;
            }
            total++;
            if (NUMERIC.matcher(v.trim()).matches()) {
                numeric++;
            }
        }
        return total > 0 && numeric * 10 >= total * 8;
    }

    private boolean looksLikeDate(String value) {
        return value != null && DATE_LIKE.matcher(value).find();
    }

    private Double toDouble(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 供接口层判断问题里是否明确要求画图 */
    public boolean wantsChart(String question) {
        if (question == null) {
            return false;
        }
        String q = question.toLowerCase(Locale.ROOT);
        return q.contains("画") || q.contains("图") || q.contains("趋势")
                || q.contains("占比") || q.contains("排行") || q.contains("分布");
    }
}