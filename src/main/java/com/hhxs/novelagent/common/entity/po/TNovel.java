package com.hhxs.novelagent.common.entity.po;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableId;
import java.io.Serializable;

import com.hhxs.novelagent.common.entity.enums.GlobalStatus;
import com.hhxs.novelagent.common.entity.enums.ReviewStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 
 * </p>
 *
 * @author HHXS
 * @since 2026-06-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("t_novel")
public class TNovel implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String title;

    /**
     * 标题全文搜索向量（由触发器自动维护）
     */
    private String titleVector;

    /**
     * 摘要描述
     */
    private String description;

    /**
     * 图片url
     */
    private String coverImage;

    /**
     * 小说字数
     */
    private Long wordCount;

    /**
     * 小说章节数
     */
    private Integer chapterCount;

    /**
     * 向量块数量（RAG统计）
     */
    private Integer vectorChunkCount;

    /**
     * 最近一次知识库更新时间
     */
    private LocalDateTime lastVectorTime;

    /**
     * 小说状态：0连载中，1已完结，2暂停更新，3已下架
     */
    private Integer novelStatus;

    /**
     * 扩展字段
     */
    private String extra;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /**
     * 是否公开：0否，1是
     */
    private GlobalStatus isGlobal;

    /**
     * 审核状态：0未审核，1审核中，2已通过
     */
    private ReviewStatus reviewStatus;


}
