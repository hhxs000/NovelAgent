package com.hhxs.novelagent.modules.document.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * RAG 对话非流式回答响应 VO
 * <p>用于 POST /api/rag/chat/send 接口的完整响应。
 * 包含原始问题、改写结果、检索阶段、回答内容和引用来源。</p>
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "非流式对话回答")
public record ChatResponseVO(
        /** 会话 ID */
        @Schema(description = "会话ID")
        Long sessionId,

        /** 用户消息 ID */
        @Schema(description = "用户消息ID")
        Long userMessageId,

        /** AI 回答消息 ID */
        @Schema(description = "回答消息ID")
        Long messageId,

        /** 用户原始问题 */
        @Schema(description = "用户原始问题")
        String originalQuery,

        /** 改写后的问题 */
        @Schema(description = "改写后的问题")
        String rewrittenQuery,

        /** 查询长度分级：SHORT / MEDIUM / LONG */
        @Schema(description = "查询长度分级：SHORT/MEDIUM/LONG")
        String queryLength,

        /** AI 回答内容 */
        @Schema(description = "AI回答内容")
        String content,

        /** 向量检索阶段：1-首轮成功，2-扩召回成功 */
        @Schema(description = "向量检索阶段：1-首轮成功，2-扩召回成功")
        Integer retrievalStage,

        /** 引用的知识库来源列表 */
        @Schema(description = "引用的知识库来源列表")
        List<ChatSourceVO> sources,

        /** Token 消耗数 */
        @Schema(description = "Token消耗数")
        Integer tokenCount
) {}
