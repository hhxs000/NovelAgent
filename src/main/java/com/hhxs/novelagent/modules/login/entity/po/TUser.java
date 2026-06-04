package com.hhxs.novelagent.modules.login.entity.po;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableId;
import java.io.Serializable;

import com.hhxs.novelagent.common.entity.enums.RoleStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 用户表
 * </p>
 *
 * @author HHXS
 * @since 2026-06-01
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("t_user")
@Schema(description = "用户实体类")
public class TUser implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String username;

    private String password;

    private String email;

    private String nickname;

    private String avatar;

    private Integer status;

    @com.baomidou.mybatisplus.annotation.TableField(typeHandler = com.hhxs.novelagent.common.handler.jsonb.JsonbTypeHandler.class)
    private String extra;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /**
     * 用户角色：0管理员，1普通用户，2超级用户，3封禁用户
     */
    private RoleStatus role;


}
