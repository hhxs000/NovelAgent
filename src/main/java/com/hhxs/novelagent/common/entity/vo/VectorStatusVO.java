package com.hhxs.novelagent.common.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 向量状态响应VO
 */
@Data
@Schema(description = "向量化状态信息")
public class VectorStatusVO {

    /**
     * 设定ID
     */
    @Schema(description = "设定ID")
    private Long settingId;

    /**
     * 向量化状态：0-未处理，1-处理中，2-已完成，3-失败
     */
    @Schema(description = "向量化状态：0-未处理，1-处理中，2-已完成，3-失败")
    private Integer vectorStatus;

    /**
     * 向量化状态描述
     */
    @Schema(description = "向量化状态描述")
    private String vectorStatusDesc;

    /**
     * 向量块数量
     */
    @Schema(description = "向量块数量")
    private Long vectorChunkCount;

    /**
     * 最后向量化时间
     */
    @Schema(description = "最后向量化时间")
    private LocalDateTime lastVectorTime;

    /**
     * 失败原因（如果状态为失败）
     */
    @Schema(description = "失败原因")
    private String failReason;
}
