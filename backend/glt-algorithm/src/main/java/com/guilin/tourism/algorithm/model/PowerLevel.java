package com.guilin.tourism.algorithm.model;

/**
 * 体力情况。对应小程序「体力情况」选项，决定累计爬升上限。
 */
public enum PowerLevel {

    EASY(1, "轻松", 260),
    MEDIUM(2, "适中", 620),
    STRONG(3, "较强", 1400);

    private final int code;
    private final String label;
    /** 单日累计爬升上限（米） */
    private final int maxClimbPerDay;

    PowerLevel(int code, String label, int maxClimbPerDay) {
        this.code = code;
        this.label = label;
        this.maxClimbPerDay = maxClimbPerDay;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public int getMaxClimbPerDay() {
        return maxClimbPerDay;
    }

    public static PowerLevel fromCode(Integer code) {
        if (code != null) {
            for (PowerLevel level : values()) {
                if (level.code == code) {
                    return level;
                }
            }
        }
        return EASY;
    }
}
