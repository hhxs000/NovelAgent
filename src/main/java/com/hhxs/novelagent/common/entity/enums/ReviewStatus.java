package com.hhxs.novelagent.common.entity.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ReviewStatus implements BaseEnum{
    READY(0, "待审核"),
    PENDING(0, "审核中"),
    APPROVED(1, "通过"),
    REJECTED(2, "拒绝");

    private final int value;
    private final String desc;

    public static ReviewStatus of(Integer value) {
        if (value == null){
            return null;
        }
        for (ReviewStatus status : ReviewStatus.values()) {
            if (status.value == value) {
                return status;
            }
        }
        return null;
    }
}
