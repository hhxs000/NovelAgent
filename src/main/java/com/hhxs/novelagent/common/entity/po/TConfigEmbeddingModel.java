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
 * Embedding模型配置表
 * </p>
 *
 * @author HHXS
 * @since 2026-06-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("t_config_embedding_model")
public class TConfigEmbeddingModel implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String modelCode;

    private String modelName;

    private String provider;

    /**
     * 向量维度（如1536, 768, 384）
     */
    private Integer dimension;

    private Integer maxTokens;

    private String description;

    private Boolean isDefault;

    private Boolean isActive;

    private LocalDateTime createTime;


}
