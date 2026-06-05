package com.hhxs.novelagent.modules.document.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * RAG 对话会话响应 VO
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "对话会话信息")
public record ChatSessionVO(
        /** 会话 ID */
        @Schema(description = "会话ID")
        Long sessionId,

        /** 会话标题 */
        @Schema(description = "会话标题")
        String title,

        /** 关联的小说 ID */
        @Schema(description = "关联的小说ID")
        Long novelId,

        /** 会话状态：0-正常，1-已删除 */
        @Schema(description = "会话状态", allowableValues = {"0", "1"})
        Integer status,

        /** 消息总数 */
        @Schema(description = "消息总数")
        Integer messageCount,

        /** 创建时间 */
        @Schema(description = "创建时间")
        LocalDateTime createTime,

        /** 最后更新时间 */
        @Schema(description = "最后更新时间")
        LocalDateTime updateTime
) {}
