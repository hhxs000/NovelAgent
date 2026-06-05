package com.hhxs.novelagent.modules.document.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * SSE thinking 事件数据
 * <p>用于 {@code event: thinking}，告知前端当前所处的处理阶段。</p>
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "SSE thinking 事件——当前处理阶段")
public record ThinkingEventVO(
        /**
         * 阶段标识
         * <ul>
         *   <li>{@code rewriting} — 正在重写问题</li>
         *   <li>{@code retrieving} — 正在进行向量检索</li>
         *   <li>{@code generating} — 正在调用 LLM 生成</li>
         * </ul>
         */
        @Schema(description = "阶段标识：rewriting/retrieving/generating")
        String stage,

        /** 检索轮次（仅 stage=retrieving 时有值，1或2） */
        @Schema(description = "检索轮次（仅retrieving时有值）")
        Integer round
) {}
