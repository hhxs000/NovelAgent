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
 * 大纲类型配置表
 * </p>
 *
 * @author HHXS
 * @since 2026-06-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("t_config_outline_type")
public class TConfigOutlineType implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String typeCode;

    private String typeName;

    private String description;

    private String parentTypeCode;

    private Integer sortOrder;

    private Boolean isActive;

    private LocalDateTime createTime;


}
