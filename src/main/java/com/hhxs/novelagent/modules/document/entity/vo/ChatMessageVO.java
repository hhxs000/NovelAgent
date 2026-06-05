package com.hhxs.novelagent.modules.document.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * RAG 对话消息响应 VO
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "对话消息信息")
public record ChatMessageVO(
        /** 消息 ID */
        @Schema(description = "消息ID")
        Long messageId,

        /** 所属会话 ID */
        @Schema(description = "所属会话ID")
        Long sessionId,

        /** 角色：user / assistant */
        @Schema(description = "角色：user-用户，assistant-AI助手")
        String role,

        /** 消息内容（AI 占位消息为 null） */
        @Schema(description = "消息内容（AI占位消息为null）")
        String content,

        /** 改写后的问题（仅 user 消息有值） */
        @Schema(description = "改写后的问题（仅用户消息有值）")
        String rewrittenQuery,

        /** 查询长度分级：SHORT / MEDIUM / LONG（仅 user 消息有值） */
        @Schema(description = "查询长度分级：SHORT/MEDIUM/LONG（仅用户消息有值）")
        String queryLength,

        /** 引用来源列表（仅 assistant 消息有值，用户消息为 null） */
        @Schema(description = "引用的知识库来源列表（仅AI消息有值，用户消息为null）")
        List<ChatSourceVO> sources,

        /** 向量检索阶段：1-首轮成功，2-扩召回成功（仅 assistant 消息有值） */
        @Schema(description = "检索阶段：1-首轮成功，2-扩召回成功（仅AI消息有值）")
        Integer retrievalStage,

        /** Token 消耗数（仅 assistant 消息有值） */
        @Schema(description = "Token消耗数（仅AI消息）")
        Integer tokenCount,

        /** 消息状态：0-占位，1-生成中，2-已完成，3-失败 */
        @Schema(description = "消息状态：0-占位，1-生成中，2-已完成，3-失败")
        Integer status,

        /** 失败原因（仅 status=3 时有值） */
        @Schema(description = "失败原因（仅失败状态有值）")
        String errorMessage,

        /** 创建时间 */
        @Schema(description = "创建时间")
        LocalDateTime createTime
) {}
