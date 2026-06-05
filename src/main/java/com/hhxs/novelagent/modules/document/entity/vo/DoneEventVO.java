package com.hhxs.novelagent.modules.document.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * SSE done 事件数据
 * <p>用于 {@code event: done}，表示整个 RAG 流程已成功完成，消息已回填。</p>
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "SSE done 事件——RAG对话完成")
public record DoneEventVO(
        /** AI 回答消息 ID（已回填完成） */
        @Schema(description = "回答消息ID")
        Long messageId,

        /** 会话 ID */
        @Schema(description = "会话ID")
        Long sessionId,

        /** Token 消耗总数 */
        @Schema(description = "Token消耗数")
        Integer tokenCount
) {}
