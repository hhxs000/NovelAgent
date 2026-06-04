package com.hhxs.novelagent.common.entity.po;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableId;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 小说大纲表
 * </p>
 *
 * @author HHXS
 * @since 2026-06-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("t_novel_outline")
public class TNovelOutline implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long novelId;

    private Long parentId;

    private String title;

    private String contentSummary;

    private String contentPath;

    private String contentHash;

    private Long contentSize;

    private Integer wordCount;

    private String outlineType;

    private Integer sortOrder;

    private String extra;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;


}
