package com.hhxs.novelagent.common.entity.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;


@Getter
@AllArgsConstructor
public enum VectorStatus implements BaseEnum{
    PENDING(0, "未处理"),
    PROCESSING(1, "处理中"),
    COMPLETED(2, "已完成"),
    FAILED(3, "失败");


    private final int value;
    private final String desc;


    public static VectorStatus of(Integer value) {
        if (value == null) {
            return null;
        }
        for (VectorStatus status : VectorStatus.values()) {
            if (status.value == value) {
                return status;
            }
        }
        return null;
    }

}
