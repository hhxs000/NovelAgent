package com.hhxs.novelagent.common.entity.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum SettingStatus implements BaseEnum {
    GLOBAL(0, "全局"),
    PRIVATE(1, "专有");

    private final int value;
    private final String desc;

    public static SettingStatus of(Integer value) {
        if(value == null){
            return null;
        }
        for (SettingStatus status : SettingStatus.values()) {
            if (status.value == value) {
                return status;
            }
        }
        return null;
    }
}
