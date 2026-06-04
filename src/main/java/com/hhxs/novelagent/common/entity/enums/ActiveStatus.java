package com.hhxs.novelagent.common.entity.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ActiveStatus implements BaseEnum {
    ACTIVE(1, "启用"),
    INACTIVE(0, "禁用");

    private final int value;
    private final String desc;

    public static ActiveStatus of(Integer value) {
        if(value == null){
            return null;
        }
        for (ActiveStatus status : ActiveStatus.values()) {
            if (status.value == value) {
                return status;
            }
        }
        return null;
    }

}
