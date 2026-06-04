package com.hhxs.novelagent.modules.document.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hhxs.novelagent.common.utils.FileUtil;
import com.hhxs.novelagent.common.constants.Result;
import com.hhxs.novelagent.common.entity.enums.*;
import com.hhxs.novelagent.modules.document.entity.dto.DocumentUploadDTO;
import com.hhxs.novelagent.modules.document.entity.po.TChapter;
import com.hhxs.novelagent.modules.document.entity.po.TGeneralSetting;
import com.hhxs.novelagent.modules.document.entity.vo.DocumentVO;
import com.hhxs.novelagent.common.entity.vo.VectorStatusVO;
import com.hhxs.novelagent.common.exception.DocumentException;
import com.hhxs.novelagent.modules.document.listener.VectorStreamProducer;
import com.hhxs.novelagent.modules.document.mapper.TChapterMapper;
import com.hhxs.novelagent.modules.document.mapper.TGeneralSettingMapper;
import com.hhxs.novelagent.modules.document.service.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 通用文档服务实现类
 * <p>支持章节文件（CHAPTER）和设定文件（SETTING）两条独立处理路径：</p>
 * <ul>
 *   <li><b>章节</b> — t_chapter 表 → sourceType=CHAPTER → RustFS chapters/{novelId}/ 路径</li>
 *   <li><b>设定</b> — t_general_setting 表 → sourceType=GENERAL_SETTING → RustFS general-docs/{userId}/ 路径</li>
 * </ul>
 * <p>向量化和 RAG 存储统一使用 Spring AI {@link VectorStore}。
 * DashScope API batch size <= 10，调用 VectorStore.add() 前自行分批。</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentServiceImpl implements IDocumentService {

    /** DashScope API 单批最大 Document 数量 */
    private static final int DASHSCOPE_MAX_BATCH_SIZE = 10;

    private final TGeneralSettingMapper generalSettingMapper;
    private final TChapterMapper chapterMapper;
    private final DocumentParserService documentParserService;
    private final DocumentValidationService validationService;
    private final TextChunkService textChunkService;
    private final DocumentTransactionService transactionService;
    private final RustFsStorageService rustFsStorageService;
    private final VectorStreamProducer vectorStreamProducer;

    /** Spring AI VectorStore（PgVectorStore），统一负责向量化 + RAG 存储 */
    private final VectorStore vectorStore;

    // ==================== 文档上传（入口：按 docType 路由） ====================

    @Override
    public Result<Void> uploadDocument(Long userId, MultipartFile file, DocumentUploadDTO dto) {

        // 1. 文档校验（不合法会直接抛异常）
        validationService.validateFile(file);

        log.info("开始上传文档: userId={}, fileName={}, docType={}",
                userId, file.getOriginalFilename(), dto.getDocType());

        // 2. 根据文档类型路由到对应处理路径
        DocumentType docType = dto.getDocType();
        try {
            switch (docType) {
                case CHAPTER -> uploadChapter(userId, file, dto);
                case SETTING -> uploadSetting(userId, file, dto);
            }
            log.info("文档上传成功: userId={}, fileName={}, docType={}",
                    userId, file.getOriginalFilename(), docType);
            return Result.success();
        } catch (DocumentException e) {
            log.error("文档上传失败: {}", e.getMessage());
            return Result.error(e.getMessage());
        } catch (Exception e) {
            log.error("文档上传失败", e);
            return Result.error("文档上传失败: " + e.getMessage());
        }
    }





    // ==================== 设定文件上传路径 ====================

    /**
     * 设定文件上传流程：t_general_setting 表 + general-docs/ 路径
     * <p>成功无返回值，失败抛异常由上层 uploadDocument 统一处理</p>
     */
    private void uploadSetting(Long userId, MultipartFile file, DocumentUploadDTO dto)
            throws IOException {

        // 判重：已存在的文档直接返回，视为上传成功
        TGeneralSetting duplicate = validationService.checkDuplicateGeneral(file);
        if (duplicate != null) {
            log.info("设定文档已存在，无需重复上传: docId={}", duplicate.getId());
            return;
        }

        String filename = file.getOriginalFilename();
        String contentKey = null;

        try {
            // 解析文档
            DocumentParserService.ParseResult parseResult;
            try (InputStream is = file.getInputStream()) {
                parseResult = documentParserService.parse(is, filename, file.getSize());
            }

            // 上传到 RustFS
            String contentHash = validationService.calculateHash(file);
            contentKey = RustFsStorageService.buildGeneralDocKey(userId, contentHash);
            rustFsStorageService.upload(contentKey, parseResult.getContent(), "text/plain; charset=utf-8");

            // 写入 t_general_setting
            Long docId = saveSettingMetadata(userId, file, dto, parseResult, contentHash, contentKey, filename);

            // 发送向量化任务（消息带 docType）
            vectorStreamProducer.sendVectorizationTask(docId, dto.getDocType(), userId, contentKey);

            log.info("设定文档上传成功: docId={}, contentKey={}", docId, contentKey);

        } catch (Exception e) {
            // 上传失败时清理 RustFS 中的文件
            deleteFromRustFs(contentKey);
            throw e;
        }
    }

    /**
     * 保存设定元数据到 t_general_setting
     */
    private Long saveSettingMetadata(Long userId, MultipartFile file, DocumentUploadDTO dto,
                                     DocumentParserService.ParseResult parseResult,
                                     String contentHash, String contentKey, String filename) {
        TGeneralSetting setting = new TGeneralSetting();
        setting.setUserId(userId);
        setting.setName(dto.getDocName() != null ? dto.getDocName()
                : FileUtil.getFileNameWithoutExtension(filename));
        setting.setDescription(dto.getDescription());
        setting.setContentSummary(parseResult.getContentSummary());
        setting.setContentHash(contentHash);
        setting.setContentSize(file.getSize());
        setting.setContentPath(contentKey);
        setting.setVectorStatus(VectorStatus.PENDING);
        setting.setType(SettingStatus.GLOBAL);
        setting.setStatus(ActiveStatus.ACTIVE);
        setting.setIsGlobal(GlobalStatus.DISABLE);
        setting.setExtra("{}");  // PostgreSQL jsonb 字段，暂用空 JSON 串

        try {
            return transactionService.saveSettingRecord(setting);
        } catch (DuplicateKeyException e) {
            log.warn("设定文档重复上传（并发）: userId={}, contentHash={}", userId, contentHash);
            TGeneralSetting existing = generalSettingMapper.selectOne(
                    new LambdaQueryWrapper<TGeneralSetting>()
                            .eq(TGeneralSetting::getUserId, userId)
                            .eq(TGeneralSetting::getContentHash, contentHash));
            if (existing != null) {
                return existing.getId();
            }
            throw new RuntimeException("文档上传失败，请重试", e);
        }
    }

    // ==================== 章节文件上传路径 ====================

    /**
     * 章节文件上传流程：t_chapter 表 + chapters/ 路径
     * <p>成功无返回值，失败抛异常由上层 uploadDocument 统一处理</p>
     */
    private void uploadChapter(Long userId, MultipartFile file, DocumentUploadDTO dto)
            throws IOException {

        // 章节必须提供 novelId
        Long novelId = dto.getNovelId();
        if (novelId == null) {
            throw new DocumentException("章节类型必须指定所属小说ID（novelId）");
        }

        // 校验小说归属（不合法会直接抛异常）
        validationService.validateNovelOwnership(novelId, userId);

        // 判重：已存在的文档直接返回，视为上传成功
        TChapter duplicate = validationService.checkDuplicateChapter(file);
        if (duplicate != null) {
            log.info("章节文档已存在，无需重复上传: chapterId={}", duplicate.getId());
            return;
        }

        String filename = file.getOriginalFilename();
        String contentKey = null;

        try {
            // 解析文档
            DocumentParserService.ParseResult parseResult;
            try (InputStream is = file.getInputStream()) {
                parseResult = documentParserService.parse(is, filename, file.getSize());
            }

            // 上传到 RustFS
            String contentHash = validationService.calculateHash(file);
            contentKey = RustFsStorageService.buildChapterDocKey(novelId, contentHash);
            rustFsStorageService.upload(contentKey, parseResult.getContent(), "text/plain; charset=utf-8");

            // 写入 t_chapter
            Long chapterId = saveChapterMetadata(novelId, file, dto, parseResult, contentHash, contentKey, filename);

            // 发送向量化任务（消息带 docType=CHAPTER）
            vectorStreamProducer.sendVectorizationTask(chapterId, dto.getDocType(), userId, contentKey);

            log.info("章节文档上传成功: chapterId={}, contentKey={}", chapterId, contentKey);

        } catch (Exception e) {
            // 上传失败时清理 RustFS 中的文件
            deleteFromRustFs(contentKey);
            throw e;
        }
    }

    /**
     * 保存章节元数据到 t_chapter
     */
    private Long saveChapterMetadata(Long novelId, MultipartFile file, DocumentUploadDTO dto,
                                     DocumentParserService.ParseResult parseResult,
                                     String contentHash, String contentKey, String filename) {
        TChapter chapter = new TChapter();
        chapter.setNovelId(novelId);
        chapter.setTitle(dto.getDocName() != null ? dto.getDocName()
                : FileUtil.getFileNameWithoutExtension(filename));
        chapter.setContentSummary(parseResult.getContentSummary());
        chapter.setContentHash(contentHash);
        chapter.setContentSize(file.getSize());
        chapter.setContentPath(contentKey);
        chapter.setVectorStatus(VectorStatus.PENDING);
        chapter.setStatus(ChapterStatus.UNRELEASED);
        chapter.setIsGlobal(GlobalStatus.DISABLE);
        chapter.setExtra("{}");  // PostgreSQL jsonb 字段，暂用空 JSON 串

        try {
            return transactionService.saveChapterRecord(chapter);
        } catch (DuplicateKeyException e) {
            log.warn("章节文档重复上传（并发）: novelId={}, contentHash={}", novelId, contentHash);
            TChapter existing = chapterMapper.selectOne(
                    new LambdaQueryWrapper<TChapter>()
                            .eq(TChapter::getNovelId, novelId)
                            .eq(TChapter::getContentHash, contentHash));
            if (existing != null) {
                return existing.getId();
            }
            throw new RuntimeException("文档上传失败，请重试", e);
        }
    }

    // ==================== 文档查询 ====================

    @Override
    public Result<List<DocumentVO>> getDocuments(Long userId) {
        List<TGeneralSetting> settings = generalSettingMapper.selectList(
                new LambdaQueryWrapper<TGeneralSetting>()
                        .eq(TGeneralSetting::getUserId, userId)
                        .eq(TGeneralSetting::getType, SettingStatus.GLOBAL)
                        .orderByDesc(TGeneralSetting::getCreateTime));

        List<DocumentVO> voList = settings.stream()
                .map(this::convertSettingToVO)
                .collect(Collectors.toList());

        return Result.success(voList);
    }

    @Override
    public Result<DocumentVO> getDocument(Long docId, Long userId) {
        // 先查设定表
        TGeneralSetting setting = generalSettingMapper.selectById(docId);
        if (setting != null && setting.getUserId().equals(userId)) {
            return Result.success(convertSettingToVO(setting));
        }

        // 再查章节表
        TChapter chapter = chapterMapper.selectById(docId);
        if (chapter != null) {
            // 需要校验小说归属
            validationService.validateNovelOwnership(chapter.getNovelId(), userId);
            return Result.success(convertChapterToVO(chapter));
        }

        return Result.error("文档不存在");
    }

    @Override
    public Result<VectorStatusVO> getVectorStatus(Long docId, Long userId) {
        VectorStatusVO vo = new VectorStatusVO();

        // 先查设定表
        TGeneralSetting setting = generalSettingMapper.selectById(docId);
        if (setting != null && setting.getUserId().equals(userId)) {
            vo.setSettingId(setting.getId());
            vo.setVectorStatus(setting.getVectorStatus().getValue());
            vo.setVectorStatusDesc(setting.getVectorStatus().getDesc());
            vo.setVectorChunkCount(setting.getVectorChunkCount());
            vo.setLastVectorTime(setting.getLastVectorTime());
            return Result.success(vo);
        }

        // 再查章节表
        TChapter chapter = chapterMapper.selectById(docId);
        if (chapter != null) {
            validationService.validateNovelOwnership(chapter.getNovelId(), userId);
            vo.setSettingId(chapter.getId());
            vo.setVectorStatus(chapter.getVectorStatus().getValue());
            vo.setVectorStatusDesc(chapter.getVectorStatus().getDesc());
            vo.setVectorChunkCount(chapter.getVectorChunkCount() != null
                    ? chapter.getVectorChunkCount().longValue() : 0L);
            vo.setLastVectorTime(chapter.getLastVectorTime());
            return Result.success(vo);
        }

        return Result.error("文档不存在");
    }

    // ==================== 文档删除 ====================

    @Override
    public Result<Void> deleteDocument(Long docId, Long userId) {
        // 先查设定表
        TGeneralSetting setting = generalSettingMapper.selectById(docId);
        if (setting != null && setting.getUserId().equals(userId)) {
            // 清理向量数据
            deleteVectorsByDocId(docId);
            // 清理数据库记录
            transactionService.deleteSettingRecord(docId);
            // 清理 RustFS 文件
            deleteFromRustFs(setting.getContentPath());
            log.info("设定文档已删除: docId={}", docId);
            return Result.success();
        }

        // 再查章节表
        TChapter chapter = chapterMapper.selectById(docId);
        if (chapter != null) {
            validationService.validateNovelOwnership(chapter.getNovelId(), userId);
            // 清理向量数据
            deleteVectorsByDocId(docId);
            // 清理数据库记录
            transactionService.deleteChapterRecord(docId);
            // 清理 RustFS 文件
            deleteFromRustFs(chapter.getContentPath());
            log.info("章节文档已删除: chapterId={}", docId);
            return Result.success();
        }

        return Result.error("文档不存在");
    }

    /**
     * 通过 VectorStore 按 metadata.d_id 过滤删除向量数据
     */
    private void deleteVectorsByDocId(Long docId) {
        try {
            vectorStore.delete(new FilterExpressionBuilder().eq("d_id", docId).build());
            log.info("已通过 VectorStore 删除向量数据: d_id={}", docId);
        } catch (Exception e) {
            log.error("通过 VectorStore 删除向量数据失败: d_id={}", docId, e);
        }
    }

    // ==================== 向量化处理（支持双路径） ====================

    @Override
    public void processVectorization(Long docId, DocumentType docType) {
        log.info("开始处理向量化任务: docId={}, docType={}", docId, docType);

        try {
                switch (docType) {
                    case CHAPTER -> doProcessChapterVectorization(docId);
                    case SETTING -> doProcessSettingVectorization(docId);
                }

        }  catch (Exception e) {
            log.error("向量化任务处理失败: docId={}, docType={}", docId, docType, e);
        }
    }

    /**
     * 处理设定文档的向量化（t_general_setting）
     */
    private void doProcessSettingVectorization(Long docId) {
        TGeneralSetting setting = generalSettingMapper.selectById(docId);
        if (setting == null) {
            log.error("设定文档不存在: docId={}", docId);
            return;
        }
        if (Objects.equals(setting.getVectorStatus(), VectorStatus.COMPLETED)) {
            log.info("设定向量化已完成，跳过: docId={}", docId);
            return;
        }

        if (!transactionService.updateSettingVectorStatus(docId, VectorStatus.PROCESSING.getValue(), null)) {
            log.warn("更新设定向量化状态失败: docId={}", docId);
            return;
        }

        try {
            String content = rustFsStorageService.downloadAsString(setting.getContentPath());
            if (content == null || content.isEmpty()) {
                throw new RuntimeException("文档内容为空");
            }

            List<TextChunkService.TextChunk> chunks = textChunkService.chunk(content);
            if (chunks.isEmpty()) {
                throw new RuntimeException("文本切分结果为空");
            }

            // Document 列表：content = 分块文本，metadata = {"d_id": docId}
            List<Document> documents = buildDocuments(chunks, docId);

            // 删除旧向量数据
            deleteVectorsByDocId(docId);

            // 分批写入 VectorStore
            addDocumentsInBatches(documents);

            transactionService.updateSettingVectorCompleted(docId, chunks.size());
            log.info("设定向量化完成: docId={}, chunkCount={}", docId, chunks.size());

        } catch (Exception e) {
            log.error("设定向量化任务失败: docId={}", docId, e);
            transactionService.updateSettingVectorStatus(docId, VectorStatus.FAILED.getValue(), null);
        }
    }

    /**
     * 处理章节文档的向量化（t_chapter）
     */
    private void doProcessChapterVectorization(Long docId) {
        TChapter chapter = chapterMapper.selectById(docId);
        if (chapter == null) {
            log.error("章节文档不存在: chapterId={}", docId);
            return;
        }
        if (Objects.equals(chapter.getVectorStatus(), VectorStatus.COMPLETED)) {
            log.info("章节向量化已完成，跳过: chapterId={}", docId);
            return;
        }

        if (!transactionService.updateChapterVectorStatus(docId, VectorStatus.PROCESSING.getValue(), null)) {
            log.warn("更新章节向量化状态失败: chapterId={}", docId);
            return;
        }

        try {
            String content = rustFsStorageService.downloadAsString(chapter.getContentPath());
            if (content == null || content.isEmpty()) {
                throw new RuntimeException("文档内容为空");
            }

            List<TextChunkService.TextChunk> chunks = textChunkService.chunk(content);
            if (chunks.isEmpty()) {
                throw new RuntimeException("文本切分结果为空");
            }

            // Document 列表：content = 分块文本，metadata = {"d_id": docId}
            List<Document> documents = buildDocuments(chunks, docId);

            // 删除旧向量数据
            deleteVectorsByDocId(docId);

            // 分批写入 VectorStore
            addDocumentsInBatches(documents);

            transactionService.updateChapterVectorCompleted(docId, chunks.size());
            log.info("章节向量化完成: chapterId={}, chunkCount={}", docId, chunks.size());

        } catch (Exception e) {
            log.error("章节向量化任务失败: chapterId={}", docId, e);
            transactionService.updateChapterVectorStatus(docId, VectorStatus.FAILED.getValue(), null);
        }
    }

    /**
     * 构建 Spring AI Document 列表
     * <p>Document.content = 分块文本，Document.metadata = {"d_id": docId}（仅此一个字段）</p>
     */
    private List<Document> buildDocuments(List<TextChunkService.TextChunk> chunks, Long docId) {
        List<Document> documents = new ArrayList<>();
        for (TextChunkService.TextChunk chunk : chunks) {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("d_id", docId);

            Document doc = new Document(chunk.getText(), metadata);
            documents.add(doc);
        }
        return documents;
    }

    /**
     * 按 DashScope API 限制分批添加到 VectorStore（每批 ≤ 10）
     */
    private void addDocumentsInBatches(List<Document> documents) {
        int totalSize = documents.size();

        for (int i = 0; i < totalSize; i += DASHSCOPE_MAX_BATCH_SIZE) {
            int end = Math.min(i + DASHSCOPE_MAX_BATCH_SIZE, totalSize);
            List<Document> batch = documents.subList(i, end);
            int batchIndex = i / DASHSCOPE_MAX_BATCH_SIZE + 1;
            int totalBatches = (int) Math.ceil((double) totalSize / DASHSCOPE_MAX_BATCH_SIZE);

            try {
                log.info("VectorStore 批次处理: batch={}/{}, size={}", batchIndex, totalBatches, batch.size());
                vectorStore.add(batch);
                log.info("VectorStore 批次完成: batch={}/{}", batchIndex, totalBatches);
            } catch (Exception e) {
                log.error("VectorStore 批次处理失败: batch={}/{}, size={}",
                        batchIndex, totalBatches, batch.size(), e);
                throw new RuntimeException(String.format(
                        "向量化处理失败（批次 %d/%d，共 %d 条）: %s",
                        batchIndex, totalBatches, batch.size(), e.getMessage()), e);
            }
        }
    }

    // ==================== 辅助方法 ====================



    /**
     * 从 RustFS 删除文件（忽略异常）
     */
    private void deleteFromRustFs(String contentKey) {
        if (contentKey == null || contentKey.isEmpty()) {
            return;
        }
        try {
            rustFsStorageService.delete(contentKey);
            log.info("RustFS 文件已删除: key={}", contentKey);
        } catch (Exception e) {
            log.error("删除 RustFS 文件失败: key={}", contentKey, e);
        }
    }

    /**
     * 设定文档 → VO
     */
    private DocumentVO convertSettingToVO(TGeneralSetting setting) {
        DocumentVO vo = new DocumentVO();
        vo.setDocId(setting.getId());
        vo.setDocType(DocumentType.SETTING.getValue());
        vo.setDocName(setting.getName());
        vo.setDescription(setting.getDescription());
        vo.setContentSummary(setting.getContentSummary());
        vo.setContentSize(setting.getContentSize());
        vo.setVectorStatus(setting.getVectorStatus() != null ? setting.getVectorStatus().getValue() : 0);
        vo.setVectorChunkCount(setting.getVectorChunkCount());
        vo.setLastVectorTime(setting.getLastVectorTime());
        vo.setCreateTime(setting.getCreateTime());
        return vo;
    }

    /**
     * 章节文档 → VO
     */
    private DocumentVO convertChapterToVO(TChapter chapter) {
        DocumentVO vo = new DocumentVO();
        vo.setDocId(chapter.getId());
        vo.setDocType(DocumentType.CHAPTER.getValue());
        vo.setNovelId(chapter.getNovelId());
        vo.setDocName(chapter.getTitle());
        vo.setContentSummary(chapter.getContentSummary());
        vo.setContentSize(chapter.getContentSize());
        vo.setVectorStatus(chapter.getVectorStatus() != null ? chapter.getVectorStatus().getValue() : 0);
        vo.setVectorChunkCount(chapter.getVectorChunkCount() != null
                ? chapter.getVectorChunkCount().longValue() : 0L);
        vo.setLastVectorTime(chapter.getLastVectorTime());
        vo.setCreateTime(chapter.getCreateTime());
        return vo;
    }
}
