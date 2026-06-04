package com.hhxs.novelagent.modules.document.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableId;
import java.io.Serializable;

import com.hhxs.novelagent.common.entity.enums.ActiveStatus;
import com.hhxs.novelagent.common.entity.enums.GlobalStatus;
import com.hhxs.novelagent.common.entity.enums.SettingStatus;
import com.hhxs.novelagent.common.entity.enums.VectorStatus;
import com.hhxs.novelagent.common.handler.jsonb.JsonbTypeHandler;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 设定表 - 内容存储在RustFS，通过type区分通用与专有
 * </p>
 *
 * @author HHXS
 * @since 2026-06-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("t_general_setting")
@Schema(description = "设定实体类")
public class TGeneralSetting implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "名称")
    private String name;

    @Schema(description = "描述")
    private String description;

    @Schema(description = "内容摘要")
    private String contentSummary;

    @Schema(description = "内容路径")
    private String contentPath;

    @Schema(description = "内容哈希")
    private String contentHash;

    @Schema(description = "内容大小")
    private Long contentSize;

    @Schema(description = "额外信息")
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String extra;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    /**
     * 向量化状态：0-未处理，1-处理中，2-已完成，3-失败
     */
    @Schema(description = "向量化状态")
    private VectorStatus vectorStatus;

    @Schema(description = "向量块数量")
    /**
     * 向量块数量
     */
    private Long vectorChunkCount;

    @Schema(description = "最后向量化时间")
    private LocalDateTime lastVectorTime;

    @Schema(description = "设定启用状态:0未启用,1启用")
    /**
     * 设定启用状态:0未启用,1启用
     */
    private ActiveStatus status;

    @Schema(description = "设定类型：0通用设定，1小说专有设定")
    /**
     * 设定类型：0通用设定，1小说专有设定
     */
    private SettingStatus type;

    @Schema(description = "是否公开：0否，1是")
    /**
     * 是否公开：0否，1是
     */
    private GlobalStatus isGlobal;


}
