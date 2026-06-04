package com.hhxs.novelagent.modules.document.service;

import com.hhxs.novelagent.common.entity.enums.VectorStatus;
import com.hhxs.novelagent.modules.document.entity.po.TChapter;
import com.hhxs.novelagent.modules.document.entity.po.TGeneralSetting;
import com.hhxs.novelagent.modules.document.mapper.TChapterMapper;
import com.hhxs.novelagent.modules.document.mapper.TGeneralSettingMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 通用文档事务服务
 * <p>管理 t_general_setting（设定）和 t_chapter（章节）的元数据事务操作。
 * 向量数据的增删由 Spring AI {@link org.springframework.ai.vectorstore.VectorStore} 统一管理。</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentTransactionService {

    private final TGeneralSettingMapper generalSettingMapper;
    private final TChapterMapper chapterMapper;

    // ==================== 设定文档（t_general_setting）事务 ====================

    /**
     * 保存设定文档元数据记录
     */
    @Transactional(rollbackFor = Exception.class)
    public Long saveSettingRecord(TGeneralSetting setting) {
        setting.setCreateTime(LocalDateTime.now());
        setting.setUpdateTime(LocalDateTime.now());
        generalSettingMapper.insert(setting);
        return setting.getId();
    }

    /**
     * 删除设定文档元数据记录
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteSettingRecord(Long docId) {
        generalSettingMapper.deleteById(docId);
    }

    /**
     * 更新设定文档向量化状态
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean updateSettingVectorStatus(Long docId, int newStatus, Integer exceptStatus) {
        TGeneralSetting setting = generalSettingMapper.selectById(docId);
        if (setting == null) {
            return false;
        }
        if (exceptStatus != null && !exceptStatus.equals(setting.getVectorStatus().getValue())) {
            log.warn("设定向量化状态不匹配，跳过更新: docId={}, current={}, except={}",
                    docId, setting.getVectorStatus(), exceptStatus);
            return false;
        }
        setting.setVectorStatus(VectorStatus.of(newStatus));
        setting.setUpdateTime(LocalDateTime.now());
        generalSettingMapper.updateById(setting);
        return true;
    }

    /**
     * 更新设定文档向量化完成状态
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateSettingVectorCompleted(Long docId, long chunkCount) {
        TGeneralSetting setting = generalSettingMapper.selectById(docId);
        if (setting != null) {
            setting.setVectorStatus(VectorStatus.COMPLETED);
            setting.setVectorChunkCount(chunkCount);
            setting.setLastVectorTime(LocalDateTime.now());
            setting.setUpdateTime(LocalDateTime.now());
            generalSettingMapper.updateById(setting);
        }
    }

    // ==================== 章节文档（t_chapter）事务 ====================

    /**
     * 保存章节文档元数据记录
     */
    @Transactional(rollbackFor = Exception.class)
    public Long saveChapterRecord(TChapter chapter) {
        chapter.setCreateTime(LocalDateTime.now());
        chapter.setUpdateTime(LocalDateTime.now());
        chapterMapper.insert(chapter);
        return chapter.getId();
    }

    /**
     * 删除章节文档元数据记录
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteChapterRecord(Long chapterId) {
        chapterMapper.deleteById(chapterId);
    }

    /**
     * 更新章节文档向量化状态
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean updateChapterVectorStatus(Long chapterId, int newStatus, Integer exceptStatus) {
        TChapter chapter = chapterMapper.selectById(chapterId);
        if (chapter == null) {
            return false;
        }
        if (exceptStatus != null && !exceptStatus.equals(chapter.getVectorStatus().getValue())) {
            log.warn("章节向量化状态不匹配，跳过更新: chapterId={}, current={}, except={}",
                    chapterId, chapter.getVectorStatus(), exceptStatus);
            return false;
        }
        chapter.setVectorStatus(VectorStatus.of(newStatus));
        chapter.setUpdateTime(LocalDateTime.now());
        chapterMapper.updateById(chapter);
        return true;
    }

    /**
     * 更新章节文档向量化完成状态
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateChapterVectorCompleted(Long chapterId, long chunkCount) {
        TChapter chapter = chapterMapper.selectById(chapterId);
        if (chapter != null) {
            chapter.setVectorStatus(VectorStatus.COMPLETED);
            chapter.setVectorChunkCount((int) chunkCount);
            chapter.setLastVectorTime(LocalDateTime.now());
            chapter.setUpdateTime(LocalDateTime.now());
            chapterMapper.updateById(chapter);
        }
    }
}
