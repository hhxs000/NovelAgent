package com.hhxs.novelagent.modules.document.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * SSE error 事件数据
 * <p>用于 {@code event: error}，表示 RAG 流程中某个阶段失败。
 * 此时 AI 占位消息已回填为失败状态（status=FAILED, errorMessage=失败原因）。</p>
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "SSE error 事件——RAG对话失败")
public record ErrorEventVO(
        /**
         * 错误类型
         * <ul>
         *   <li>{@code RETRIEVAL_FAILED} — 两阶段检索均未找到有效结果</li>
         *   <li>{@code LLM_FAILED} — LLM 调用失败</li>
         *   <li>{@code UNKNOWN} — 未知异常</li>
         * </ul>
         */
        @Schema(description = "错误类型：RETRIEVAL_FAILED/LLM_FAILED/UNKNOWN")
        String errorType,

        /** 用户可读的错误描述 */
        @Schema(description = "错误描述")
        String message,

        /** AI 占位消息 ID（已回填为失败状态） */
        @Schema(description = "失败的AI消息ID（已回填）")
        Long messageId
) {}
