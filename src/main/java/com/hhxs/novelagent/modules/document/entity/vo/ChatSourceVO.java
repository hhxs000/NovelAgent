package com.hhxs.novelagent.modules.document.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * RAG 对话引用来源 VO
 * <p>表示一条回答所引用的知识库文档片段</p>
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "对话引用的知识库来源")
public record ChatSourceVO(
        /** 文档 ID（对应 t_general_setting.id 或 t_chapter.id） */
        @Schema(description = "文档ID")
        Long docId,

        /** 文档名称 */
        @Schema(description = "文档名称")
        String docName,

        /** 文档类型：0-章节，1-设定 */
        @Schema(description = "文档类型：0-章节，1-设定")
        Integer docType,

        /** 向量块 ID */
        @Schema(description = "向量块ID")
        Long chunkId,

        /** 片段文本内容 */
        @Schema(description = "检索到的片段文本")
        String chunkText,

        /** 相似度得分（0~1） */
        @Schema(description = "相似度得分（0~1）")
        Double score
) {}
