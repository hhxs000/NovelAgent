package com.hhxs.novelagent.modules.login.service;

import com.hhxs.novelagent.common.constants.Result;
import com.hhxs.novelagent.modules.login.entity.dto.LoginDTO;
import com.hhxs.novelagent.modules.login.entity.dto.RegisterDTO;
import com.hhxs.novelagent.modules.login.entity.vo.LoginVO;
import com.hhxs.novelagent.modules.login.entity.vo.UserVO;

/**
 * 认证服务接口
 */
public interface IAuthService {

    /**
     * 用户登录
     *
     * @param dto      登录请求参数
     * @param clientIp 客户端 IP（用于防暴力破解）
     * @return 登录响应结果（包含Token）
     */
    Result<LoginVO> login(LoginDTO dto, String clientIp);

    /**
     * 用户登出
     *
     * @return 登出响应结果
     */
    Result<Void> logout();

    /**
     * 获取当前用户信息
     *
     * @return 用户信息
     */
    Result<UserVO> getUserInfo();

    /**
     * 用户注册
     *
     * @param dto 注册请求参数
     * @return 注册响应结果
     */
    Result<Void> register(RegisterDTO dto);
}
