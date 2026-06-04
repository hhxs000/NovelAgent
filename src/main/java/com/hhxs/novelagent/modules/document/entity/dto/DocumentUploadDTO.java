package com.hhxs.novelagent.modules.document.entity.dto;

import com.hhxs.novelagent.common.entity.enums.DocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 通用文档上传请求DTO
 * <p>支持章节文件（CHAPTER）和设定文件（SETTING）两种类型，各自走专属处理路径</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
@Data
@Schema(description = "通用文档上传请求参数")
public class DocumentUploadDTO {

    /**
     * 文档类型：0-章节，1-设定（必填）
     */
    @Schema(description = "文档类型：0-章节，1-设定", requiredMode = Schema.RequiredMode.REQUIRED)
    private DocumentType docType;

    /**
     * 所属小说ID（章节类型时必填）
     */
    @Schema(description = "所属小说ID（章节类型时必填）")
    private Long novelId;

    /**
     * 文档名称（可选，默认使用文件名）
     */
    @Schema(description = "文档名称（可选，默认使用文件名）")
    private String docName;

    /**
     * 文档描述
     */
    @Schema(description = "文档描述")
    private String description;
}
