package com.guilin.tourism.algorithm.config;

import com.guilin.tourism.algorithm.model.PersonaType;
import lombok.Data;

import java.util.List;

/**
 * 人群标签权重画像。
 * 遗传算法用这组权重把「亲子」「老年」「摄影」等抽象标签翻译成适应度函数中的具体奖惩。
 */
@Data
public class PersonaProfile {

    /** 偏好景点类型匹配权重 */
    private double typeWeight;
    /** 爬升惩罚权重（越大越怕爬山） */
    private double climbWeight;
    /** 拥挤度惩罚权重 */
    private double crowdWeight;
    /** 超预算惩罚权重 */
    private double budgetWeight;
    /** 评分奖励权重 */
    private double ratingWeight;
    /** 类型多样性奖励权重 */
    private double varietyWeight;
    /** 地理紧凑奖励权重（减少路上耗时） */
    private double compactWeight;
    /** 爬升奖励权重，徒步人群为正 */
    private double hikeReward;
    /** 步行距离惩罚权重，亲子与老年人群较高 */
    private double walkWeight;
    /** 强偏好景点类型：1自然 2人文 3体验 6观景机位 */
    private Integer preferType;
    /** 是否优先缓坡路线 */
    private boolean preferRamp;

    public static PersonaProfile of(PersonaType persona) {
        PersonaProfile p = new PersonaProfile();
        switch (persona) {
            case PHOTO -> {
                p.typeWeight = 0.70; p.climbWeight = 0.25; p.crowdWeight = 0.45;
                p.budgetWeight = 0.20; p.ratingWeight = 0.35; p.varietyWeight = 0.20;
                p.compactWeight = 0.25; p.hikeReward = 0.10; p.preferType = 6;
            }
            case FAMILY -> {
                p.typeWeight = 0.65; p.climbWeight = 0.60; p.crowdWeight = 0.40;
                p.budgetWeight = 0.35; p.ratingWeight = 0.30; p.varietyWeight = 0.40;
                p.compactWeight = 0.45; p.hikeReward = 0.00; p.walkWeight = 0.45; p.preferType = 3;
                p.preferRamp = true;
            }
            case ELDER -> {
                p.typeWeight = 0.60; p.climbWeight = 0.95; p.crowdWeight = 0.45;
                p.budgetWeight = 0.30; p.ratingWeight = 0.35; p.varietyWeight = 0.30;
                p.compactWeight = 0.50; p.hikeReward = 0.00; p.walkWeight = 0.65; p.preferType = 2;
                p.preferRamp = true;
            }
            case HIKING -> {
                p.typeWeight = 0.55; p.climbWeight = -0.15; p.crowdWeight = 0.15;
                p.budgetWeight = 0.20; p.ratingWeight = 0.25; p.varietyWeight = 0.25;
                p.compactWeight = 0.15; p.hikeReward = 0.50; p.walkWeight = 0.00; p.preferType = 1;
            }
            default -> {
                p.typeWeight = 0.55; p.climbWeight = 0.35; p.crowdWeight = 0.30;
                p.budgetWeight = 0.45; p.ratingWeight = 0.25; p.varietyWeight = 0.35;
                p.compactWeight = 0.40; p.hikeReward = 0.00; p.walkWeight = 0.20; p.preferType = 1;
            }
        }
        return p;
    }

    /**
     * 多标签权重融合：主标签占 60%，次标签占 40%。
     * 对应小程序「最多选择 2 个标签做权重融合」的产品设计。
     */
    public static PersonaProfile merge(List<PersonaType> personas) {
        if (personas == null || personas.isEmpty()) {
            return of(PersonaType.NORMAL);
        }
        if (personas.size() == 1) {
            return of(personas.get(0));
        }
        PersonaProfile a = of(personas.get(0));
        PersonaProfile b = of(personas.get(1));
        PersonaProfile m = new PersonaProfile();
        m.typeWeight = mix(a.typeWeight, b.typeWeight);
        m.climbWeight = mix(a.climbWeight, b.climbWeight);
        m.crowdWeight = mix(a.crowdWeight, b.crowdWeight);
        m.budgetWeight = mix(a.budgetWeight, b.budgetWeight);
        m.ratingWeight = mix(a.ratingWeight, b.ratingWeight);
        m.varietyWeight = mix(a.varietyWeight, b.varietyWeight);
        m.compactWeight = mix(a.compactWeight, b.compactWeight);
        m.hikeReward = mix(a.hikeReward, b.hikeReward);
        m.walkWeight = mix(a.walkWeight, b.walkWeight);
        m.preferType = a.preferType;
        m.preferRamp = a.preferRamp || b.preferRamp;
        return m;
    }

    private static double mix(double a, double b) {
        return a * 0.6 + b * 0.4;
    }

    /**
     * 按求解策略微调权重，保证三种策略产出的方案有实质差异：
     * 高效优选更看重不绕路，慢游人文更看重类型多样，错峰小众把人流权重放大。
     */
    public PersonaProfile forStrategy(int strategyCode) {
        PersonaProfile p = new PersonaProfile();
        p.typeWeight = typeWeight;
        p.climbWeight = climbWeight;
        p.crowdWeight = crowdWeight;
        p.budgetWeight = budgetWeight;
        p.ratingWeight = ratingWeight;
        p.varietyWeight = varietyWeight;
        p.compactWeight = compactWeight;
        p.hikeReward = hikeReward;
        p.walkWeight = walkWeight;
        p.preferType = preferType;
        p.preferRamp = preferRamp;
        switch (strategyCode) {
            case 1 -> p.compactWeight = compactWeight * 1.6;
            case 2 -> {
                p.varietyWeight = varietyWeight * 1.8;
                p.preferType = preferType != null && preferType == 3 ? 3 : 2;
            }
            case 3 -> {
                p.crowdWeight = crowdWeight * 1.9;
                p.compactWeight = compactWeight * 0.5;
            }
            default -> {
            }
        }
        return p;
    }
}
