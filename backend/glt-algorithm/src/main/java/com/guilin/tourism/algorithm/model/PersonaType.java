package com.guilin.tourism.algorithm.model;

/**
 * 游客人群标签。对应小程序「选择人群标签」步骤，最多可同时选 2 个做权重融合。
 */
public enum PersonaType {

    NORMAL(1, "普通游客", "经典精华"),
    PHOTO(2, "摄影爱好者", "光影机位"),
    FAMILY(3, "亲子家庭", "亲子轻松"),
    ELDER(4, "老年游客", "适老舒缓"),
    HIKING(5, "徒步爱好者", "山野徒步");

    private final int code;
    private final String label;
    private final String theme;

    PersonaType(int code, String label, String theme) {
        this.code = code;
        this.label = label;
        this.theme = theme;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /** 用于生成路线名称的主题词，如「光影机位」 */
    public String getTheme() {
        return theme;
    }

    public static PersonaType fromCode(Integer code) {
        if (code != null) {
            for (PersonaType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        return NORMAL;
    }
}
