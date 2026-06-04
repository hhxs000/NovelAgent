package com.hhxs.novelagent.common.entity.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 文档类型枚举
 * <p>区分上传文件的类型，决定走章节处理路径还是设定处理路径</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
@Getter
@AllArgsConstructor
public enum DocumentType implements BaseEnum {

    /** 章节文件 — 走 t_chapter 表 + sourceType=CHAPTER */
    CHAPTER(0, "章节"),

    /** 设定文件 — 走 t_general_setting 表 + sourceType=GENERAL_SETTING */
    SETTING(1, "设定");

    private final int value;
    private final String desc;

    public static DocumentType of(Integer value) {
        if (value == null) {
            return null;
        }
        for (DocumentType type : DocumentType.values()) {
            if (type.value == value) {
                return type;
            }
        }
        return null;
    }
}
