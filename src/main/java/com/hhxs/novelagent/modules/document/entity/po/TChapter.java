package com.hhxs.novelagent.modules.document.entity.po;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableId;
import java.io.Serializable;

import com.hhxs.novelagent.common.entity.enums.ChapterStatus;
import com.hhxs.novelagent.common.entity.enums.GlobalStatus;
import com.hhxs.novelagent.common.entity.enums.VectorStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 章节表
 * </p>
 *
 * @author HHXS
 * @since 2026-06-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("t_chapter")
public class TChapter implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long novelId;

    private String title;

    /**
     * 文件摘要
     */
    private String contentSummary;

    /**
     * 文件路径
     */
    private String contentPath;

    /**
     * 文件哈希值
     */
    private String contentHash;

    /**
     * 文本长度
     */
    private Long contentSize;

    /**
     * 章节号
     */
    private Integer chapterNumber;

    /**
     * 字数
     */
    private Integer wordCount;

    /**
     * 向量化状态：0-未处理，1-处理中，2-已完成，3-失败
     */
    private VectorStatus vectorStatus;

    /**
     * 向量块数量
     */
    private Integer vectorChunkCount;

    /**
     * 最近一次知识库更新时间
     */
    private LocalDateTime lastVectorTime;

    /**
     * 章节状态：0未发布，1已发布，2已删除
     */
    private ChapterStatus status;

    @com.baomidou.mybatisplus.annotation.TableField(typeHandler = com.hhxs.novelagent.common.handler.jsonb.JsonbTypeHandler.class)
    private String extra;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /**
     * 是否公开：0否，1是
     */
    private GlobalStatus isGlobal;

    /**
     * 真正删除倒计时
     */
    private LocalDateTime deleteTime;


}
