package com.hhxs.novelagent.modules.login.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 用户信息VO
 */
@Data
@Schema(description = "用户信息")
public class UserVO {

    /** 用户ID */
    @Schema(description = "用户ID")
    private Long id;

    /** 用户名 */
    @Schema(description = "用户名")
    private String username;

    /** 昵称 */
    @Schema(description = "昵称")
    private String nickname;

    /** 头像URL */
    @Schema(description = "头像URL")
    private String avatar;

    /** 邮箱 */
    @Schema(description = "邮箱")
    private String email;
}
