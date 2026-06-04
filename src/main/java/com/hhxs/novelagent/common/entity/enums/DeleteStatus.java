package com.hhxs.novelagent.common.entity.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum DeleteStatus implements BaseEnum{
    NORMAL(0, "正常"),
    DELETED(1, "删除");

    private final int value;
    private final String desc;

    public static DeleteStatus of(Integer value) {
        if (value == null) {
            return null;
        }
        for (DeleteStatus status : DeleteStatus.values()) {
            if (status.value == value) {
                return status;
            }
        }
        return null;
    }
}
