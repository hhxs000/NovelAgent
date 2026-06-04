package com.hhxs.novelagent.common.entity.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum GlobalStatus implements BaseEnum{
    ENABLE(1, "公开"),
    DISABLE(0, "私有");

    private final int value;
    private final String desc;


    public static GlobalStatus of(Integer value) {
        if (value == null) {
            return null;
        }
        for (GlobalStatus status : GlobalStatus.values()) {
            if (status.value == value) {
                return status;
            }
        }
        return null;
    }


}
