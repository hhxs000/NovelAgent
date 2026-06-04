package com.hhxs.novelagent.modules.document.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hhxs.novelagent.common.utils.FileUtil;
import com.hhxs.novelagent.config.TikaProperties;
import com.hhxs.novelagent.modules.document.entity.po.TChapter;
import com.hhxs.novelagent.modules.document.entity.po.TGeneralSetting;
import com.hhxs.novelagent.common.entity.po.TNovel;
import com.hhxs.novelagent.common.exception.DocumentException;
import com.hhxs.novelagent.modules.document.mapper.TChapterMapper;
import com.hhxs.novelagent.modules.document.mapper.TGeneralSettingMapper;
import com.hhxs.novelagent.mapper.TNovelMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * 文档验证服务
 * <p>
 * 负责文档上传前的各项校验工作，将验证逻辑从主业务流程中解耦。
 * 包括：文件格式校验、MIME 类型校验、文件大小校验、文档全量判重。
 * </p>
 *
 * <p>白名单配置通过 {@link TikaProperties} 注入，不再硬编码</p>
 *
 * @author NovelAgent
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentValidationService {

    private final TikaProperties tikaProperties;
    private final TGeneralSettingMapper generalSettingMapper;
    private final TChapterMapper chapterMapper;
    private final TNovelMapper novelMapper;

    /**
     * 校验上传文件是否合法
     * <p>包括：非空校验、文件名校验、扩展名白名单校验、MIME 类型校验、文件大小校验</p>
     *
     * @param file 上传的文件
     * @throws IllegalArgumentException 校验不通过
     */
    public void validateFile(MultipartFile file) {
        // 1. 非空校验
        if (file == null || file.isEmpty()) {
            throw new DocumentException("上传文件不能为空");
        }

        // 2. 文件名校验
        String filename = file.getOriginalFilename();
        if (filename == null || filename.isEmpty()) {
            throw new DocumentException("文件名不能为空");
        }

        // 3. 扩展名白名单校验（使用 TikaProperties 配置的白名单）
        if (!FileUtil.isValidExtension(filename, tikaProperties.getAllowExtensions())) {
            throw new DocumentException(
                    "不支持的文件格式，仅支持: " + String.join(", ", tikaProperties.getAllowExtensions()));
        }

        // 4. 文件大小校验（≥5MB 拒绝）
        if (file.getSize() >= tikaProperties.getMaxFileSize()) {
            throw new DocumentException(
                    String.format("文件过大，最大支持 %.1fMB",
                            tikaProperties.getMaxFileSize() / (1024.0 * 1024.0)));
        }
    }

    /**
     * 校验 MIME 类型是否在允许的白名单中
     * <p>防止扩展名伪造攻击，双重校验</p>
     *
     * @param mimeType Tika 检测到的 MIME 类型
     * @throws IllegalArgumentException MIME 类型不合法
     */
    public void validateMimeType(String mimeType) {
        if (!FileUtil.isValidMimeType(mimeType, tikaProperties.getAllowFileTypes())) {
            throw new DocumentException("不支持的文件类型: " + mimeType);
        }
    }

    /**
     * 校验小说是否存在且属于当前用户
     *
     * @param novelId 小说ID
     * @param userId  用户ID
     * @return 小说对象
     * @throws IllegalArgumentException 小说不存在或无权操作
     */
    public TNovel validateNovelOwnership(Long novelId, Long userId) {
        TNovel novel = novelMapper.selectById(novelId);
        if (novel == null) {
            throw new DocumentException("小说不存在");
        }
        if (!novel.getUserId().equals(userId)) {
            throw new DocumentException("无权操作此小说");
        }
        return novel;
    }

    /**
     * 计算文件内容的 SHA-256 Hash
     *
     * @param file 上传的文件
     * @return SHA-256 Hash 字符串
     * @throws IOException IO异常
     */
    public String calculateHash(MultipartFile file) throws IOException {
        try (InputStream inputStream = file.getInputStream()) {
            return FileUtil.calculateSha256(inputStream);
        }
    }

    /**
     * 通用文档全量判重：检查是否存在内容相同的通用文档
     * <p>使用 SHA-256 计算文档内容 Hash，查询 t_general_setting 表</p>
     *
     * @param file 上传的文件
     * @return 已存在的文档记录（如果重复），否则返回 null
     * @throws IOException IO异常
     */
    public TGeneralSetting checkDuplicateGeneral(MultipartFile file) throws IOException {
        // 计算文档 Hash
        String contentHash;
        try (InputStream inputStream = file.getInputStream()) {
            contentHash = FileUtil.calculateSha256(inputStream);
        }

        // 全量判重：全局查询
        TGeneralSetting existing = generalSettingMapper.selectOne(
                new LambdaQueryWrapper<TGeneralSetting>()
                        .eq(TGeneralSetting::getContentHash, contentHash)
        );

        if (existing != null) {
            log.info("通用文档已存在（全量判重命中）: docId={}, contentHash={}",
                    existing.getId(), contentHash);
        }

        return existing;
    }

    /**
     * 章节文档全量判重：检查是否存在内容相同的章节文档
     * <p>使用 SHA-256 计算文档内容 Hash，查询 t_chapter 表（全小说范围判重）</p>
     *
     * @param file 上传的文件
     * @return 已存在的章节记录（如果重复），否则返回 null
     * @throws IOException IO异常
     */
    public TChapter checkDuplicateChapter(MultipartFile file) throws IOException {
        String contentHash;
        try (InputStream inputStream = file.getInputStream()) {
            contentHash = FileUtil.calculateSha256(inputStream);
        }

        TChapter existing = chapterMapper.selectOne(
                new LambdaQueryWrapper<TChapter>()
                        .eq(TChapter::getContentHash, contentHash)
        );

        if (existing != null) {
            log.info("章节文档已存在（全量判重命中）: chapterId={}, contentHash={}",
                    existing.getId(), contentHash);
        }

        return existing;
    }
}
