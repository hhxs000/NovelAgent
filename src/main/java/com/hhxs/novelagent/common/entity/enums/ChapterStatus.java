package com.hhxs.novelagent.common.entity.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ChapterStatus implements BaseEnum{
    UNRELEASED(0, "未发布"),
    RELEASED(1, "已发布"),
    DELETED(2, "已删除");

    private final int value;
    private final String desc;

    public static ChapterStatus of(Integer value) {
        if (value == null) {
            return null;
        }
        for (ChapterStatus status : ChapterStatus.values()) {
            if (status.value == value) {
                return status;
            }
        }
        return null;
    }


}
