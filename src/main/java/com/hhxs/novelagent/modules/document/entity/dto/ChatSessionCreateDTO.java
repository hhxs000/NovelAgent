package com.hhxs.novelagent.modules.document.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 创建 RAG 对话会话请求 DTO
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "创建对话会话请求参数")
public record ChatSessionCreateDTO(
        /** 关联的小说 ID（可选，用于限定知识库检索范围） */
        @Schema(description = "小说ID，用于限定知识库检索范围")
        Long novelId,

        /** 会话标题（可选，不传则默认"新对话"） */
        @Schema(description = "会话标题，不传则默认\"新对话\"", maxLength = 200)
        String title
) {}
