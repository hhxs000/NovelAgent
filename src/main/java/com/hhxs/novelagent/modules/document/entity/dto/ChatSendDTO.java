package com.hhxs.novelagent.modules.document.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 发送 RAG 对话消息请求 DTO
 * <p>用户传入的 topK 会覆盖查询长度分级自动决定的 topK；
 * 不传则使用分级默认值（SHORT=8, MEDIUM=5, LONG=3）。</p>
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "发送对话消息请求参数")
public record ChatSendDTO(
        /** 会话 ID（必填） */
        @NotNull(message = "会话ID不能为空")
        @Schema(description = "会话ID", requiredMode = Schema.RequiredMode.REQUIRED)
        Long sessionId,

        /** 用户消息内容（必填） */
        @NotBlank(message = "消息内容不能为空")
        @Schema(description = "用户消息内容", requiredMode = Schema.RequiredMode.REQUIRED)
        String message,

        /** 检索片段数（可选，覆盖查询长度分级默认值；不传则 SHORT=8/MEDIUM=5/LONG=3） */
        @Schema(description = "向量检索返回的片段数，覆盖分级默认值", defaultValue = "0", minimum = "1", maximum = "20")
        Integer topK,

        /** 小说 ID（可选，用于与 session 的 novelId 取交集限定检索范围） */
        @Schema(description = "小说ID，用于限定检索范围")
        Long novelId
) {}
