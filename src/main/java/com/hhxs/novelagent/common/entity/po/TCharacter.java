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
 * 人物表
 * </p>
 *
 * @author HHXS
 * @since 2026-06-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("t_character")
public class TCharacter implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long novelId;

    private String name;

    private String avatar;

    private Integer gender;

    private String age;

    private String identity;

    private String descriptionSummary;

    private String descriptionPath;

    private String personalityPath;

    private String backgroundPath;

    private String contentHash;

    private Long contentSize;

    private String extra;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;


}
