package com.hhxs.novelagent.modules.document.service;

import com.hhxs.novelagent.common.constants.Result;
import com.hhxs.novelagent.modules.document.entity.dto.DocumentUploadDTO;
import com.hhxs.novelagent.common.entity.enums.DocumentType;
import com.hhxs.novelagent.modules.document.entity.vo.DocumentVO;
import com.hhxs.novelagent.common.entity.vo.VectorStatusVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 通用文档服务接口
 * <p>支持章节文件（CHAPTER）和设定文件（SETTING）两种类型，各自走专属处理路径：
 * 章节走 t_chapter 表 + sourceType=CHAPTER，设定走 t_general_setting + sourceType=GENERAL_SETTING。</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
public interface IDocumentService {

    /**
     * 上传通用文档
     * <p>根据 dto.docType 路由到章节或设定处理路径</p>
     *
     * @param userId 用户ID
     * @param file   上传的文件
     * @param dto    上传参数（含 docType、novelId 等）
     * @return 文档信息
     */
    Result<Void> uploadDocument(Long userId, MultipartFile file, DocumentUploadDTO dto);

    /**
     * 获取设定文档列表
     *
     * @param userId 用户ID
     * @return 设定文档列表
     */
    Result<List<DocumentVO>> getDocuments(Long userId);

    /**
     * 获取文档详情
     *
     * @param docId  文档ID
     * @param userId 用户ID
     * @return 文档信息
     */
    Result<DocumentVO> getDocument(Long docId, Long userId);

    /**
     * 获取向量化状态
     *
     * @param docId  文档ID
     * @param userId 用户ID
     * @return 向量化状态
     */
    Result<VectorStatusVO> getVectorStatus(Long docId, Long userId);

    /**
     * 删除文档
     *
     * @param docId  文档ID
     * @param userId 用户ID
     * @return 操作结果
     */
    Result<Void> deleteDocument(Long docId, Long userId);

    /**
     * 处理向量化任务
     * <p>由 RedisStream 消费者调用，根据 docType 路由到章节或设定向量的处理逻辑</p>
     *
     * @param docId   文档ID
     * @param docType 文档类型（CHAPTER / SETTING）
     */
    void processVectorization(Long docId, DocumentType docType);
}
