package com.hhxs.novelagent.modules.document;

import cn.dev33.satoken.stp.StpUtil;
import com.hhxs.novelagent.common.constants.Result;
import com.hhxs.novelagent.modules.document.entity.dto.DocumentUploadDTO;
import com.hhxs.novelagent.common.entity.enums.DocumentType;
import com.hhxs.novelagent.modules.document.entity.vo.DocumentVO;
import com.hhxs.novelagent.common.entity.vo.VectorStatusVO;
import com.hhxs.novelagent.modules.document.service.IDocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 通用文档控制器
 * <p>支持章节文件（CHAPTER）和设定文件（SETTING）两种上传类型，各自走专属处理路径</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
@Tag(name = "通用文档管理", description = "通用文档知识库上传、查询、删除等接口（支持章节/设定两种类型）")
@RestController
@RequestMapping("/api/document")
@RequiredArgsConstructor
public class DocumentController {

    private final IDocumentService documentService;



    /**
     * 上传通用文档
     * <p>支持 PDF、DOCX、TXT、MD 格式，最大 5MB。
     * docType=0 为章节文件（需传 novelId），docType=1 为设定文件。</p>
     */
    @Operation(summary = "上传通用文档", description = "docType: 0-章节, 1-设定。章节类型需传 novelId")
    @PostMapping("/upload")
    public Result<Void> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam("docType") Integer docType,
            @RequestParam(value = "novelId", required = false) Long novelId,
            @RequestParam(value = "docName", required = false) String docName,
            @RequestParam(value = "description", required = false) String description) {

        Long userId = StpUtil.getLoginIdAsLong();

        // 使用 record 构造器构建 DTO
        DocumentUploadDTO dto = new DocumentUploadDTO(
                DocumentType.of(docType),
                novelId,
                docName,
                description
        );

        return documentService.uploadDocument(userId, file, dto);
    }

    /**
     * 获取文档列表（设定类型）
     */
    @Operation(summary = "获取设定文档列表")
    @GetMapping("/list")
    public Result<List<DocumentVO>> getDocuments() {
        Long userId = StpUtil.getLoginIdAsLong();
        return documentService.getDocuments(userId);
    }

    /**
     * 获取文档详情
     */
    @Operation(summary = "获取文档详情")
    @GetMapping("/{docId}")
    public Result<DocumentVO> getDocument(@PathVariable Long docId) {
        Long userId = StpUtil.getLoginIdAsLong();
        return documentService.getDocument(docId, userId);
    }

    /**
     * 获取向量化状态
     */
    @Operation(summary = "获取向量化状态")
    @GetMapping("/{docId}/vector-status")
    public Result<VectorStatusVO> getVectorStatus(@PathVariable Long docId) {
        Long userId = StpUtil.getLoginIdAsLong();
        return documentService.getVectorStatus(docId, userId);
    }

    /**
     * 删除文档
     */
    @Operation(summary = "删除文档")
    @DeleteMapping("/{docId}")
    public Result<Void> deleteDocument(@PathVariable Long docId) {
        Long userId = StpUtil.getLoginIdAsLong();
        return documentService.deleteDocument(docId, userId);
    }
}
