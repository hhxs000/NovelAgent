package com.hhxs.novelagent.modules.document.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通用文档响应VO
 * <p>支持章节文件和设定文件两种类型的响应数据</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
@Data
@Schema(description = "通用文档信息")
public class DocumentVO {

    /**
     * 文档ID（章节类型对应 t_chapter.id，设定类型对应 t_general_setting.id）
     */
    @Schema(description = "文档ID")
    private Long docId;

    /**
     * 文档类型：0-章节，1-设定
     */
    @Schema(description = "文档类型：0-章节，1-设定")
    private Integer docType;

    /**
     * 所属小说ID（仅章节类型有效）
     */
    @Schema(description = "所属小说ID（仅章节类型有效）")
    private Long novelId;

    /**
     * 文档名称
     */
    @Schema(description = "文档名称")
    private String docName;

    /**
     * 文档描述
     */
    @Schema(description = "文档描述")
    private String description;

    /**
     * 内容摘要
     */
    @Schema(description = "内容摘要")
    private String contentSummary;

    /**
     * 内容大小（字节）
     */
    @Schema(description = "内容大小（字节）")
    private Long contentSize;

    /**
     * 向量化状态：0-未处理，1-处理中，2-已完成，3-失败
     */
    @Schema(description = "向量化状态：0-未处理，1-处理中，2-已完成，3-失败")
    private Integer vectorStatus;

    /**
     * 向量块数量
     */
    @Schema(description = "向量块数量")
    private Long vectorChunkCount;

    /**
     * 最后向量化时间
     */
    @Schema(description = "最后向量化时间")
    private LocalDateTime lastVectorTime;

    /**
     * 创建时间
     */
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    /**
     * 上传成功消息
     */
    @Schema(description = "上传成功消息")
    private String message;
}
