package com.hhxs.novelagent.modules.document.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * SSE chunk 事件数据
 * <p>用于 {@code event: chunk}，承载 LLM 流式生成的文本片段。</p>
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "SSE chunk 事件——LLM 生成的文本片段")
public record ChunkEventVO(
        /** 生成的文本片段（一个 token 或短句） */
        @Schema(description = "生成的文本片段")
        String content
) {}
