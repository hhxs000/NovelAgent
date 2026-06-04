package com.hhxs.novelagent.common.entity.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum RoleStatus implements BaseEnum{
    ADMIN(0,"管理员"),
    NORMAL_USER(1,"普通用户"),
    SUPER_USER(2,"超级用户"),
    BANNED_USER(3,"封禁用户");

    private final int value;
    private final String desc;

    public static RoleStatus of(Integer value) {
        if(value == null){
            return null;
        }
        for (RoleStatus status : RoleStatus.values()) {
            if (status.value == value) {
                return status;
            }
        }
        return null;
    }
}
