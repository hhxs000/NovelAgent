package com.hhxs.novelagent.common.entity.po;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableId;
import java.io.Serializable;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 会话-章节关联表（多对多）
 * </p>
 *
 * @author HHXS
 * @since 2026-06-05
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("t_chat_session_chapter")
@Schema(description = "会话-章节关联表（多对多）")
public class TChatSessionChapter implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "会话ID，删除会话时级联删除映射行")
    private Long sessionId;

    @Schema(description = "章节ID，删除章节时级联删除映射行，不删除会话")
    private Long chapterId;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
