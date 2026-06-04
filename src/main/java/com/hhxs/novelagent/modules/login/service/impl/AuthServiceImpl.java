package com.hhxs.novelagent.modules.login.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hhxs.novelagent.common.utils.PasswordEncoder;
import com.hhxs.novelagent.common.constants.Result;
import com.hhxs.novelagent.modules.login.entity.dto.LoginDTO;
import com.hhxs.novelagent.modules.login.entity.dto.RegisterDTO;
import com.hhxs.novelagent.modules.login.entity.po.TUser;
import com.hhxs.novelagent.modules.login.entity.vo.LoginVO;
import com.hhxs.novelagent.modules.login.entity.vo.UserVO;
import com.hhxs.novelagent.modules.login.mapper.TUserMapper;
import com.hhxs.novelagent.modules.login.service.IAuthService;
import com.hhxs.novelagent.modules.login.service.LoginAttemptService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 认证服务实现类
 * 支持同端互斥登录，会话数据自动存储到 Redis
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements IAuthService {

    private final TUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;

    @Override
    public Result<LoginVO> login(LoginDTO dto, String clientIp) {
        // 1. 检查 IP 是否被锁定（防暴力破解）
        if (loginAttemptService.isLocked(clientIp)) {
            log.warn("IP 被锁定，登录被拒绝: ip={}", clientIp);
            return Result.error(429, "登录尝试次数过多，请" + 30 + "秒后再试");
        }

        // 2. 根据用户名查询用户
        TUser user = userMapper.selectOne(
                new LambdaQueryWrapper<TUser>()
                        .eq(TUser::getUsername, dto.getUsername())
        );

        // 3. 用户不存在（使用相同的错误消息，防止用户枚举攻击）
        if (user == null) {
            loginAttemptService.loginFailed(clientIp);
            return Result.error("用户名或密码错误");
        }

        // 4. 密码校验（BCrypt）
        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            loginAttemptService.loginFailed(clientIp);
            return Result.error("用户名或密码错误");
        }

        // 5. 检查用户状态
        if (user.getStatus() != null && user.getStatus() != 1) {
            return Result.error("账号已被禁用");
        }

        // 6. 登录成功，清除尝试次数
        loginAttemptService.loginSucceeded(clientIp);

        // 7. 获取设备标识（默认 web）
        String device = dto.getDevice() != null ? dto.getDevice() : "web";

        // 8. Sa-Token 登录（同端互斥登录）
        // 当 is-concurrent=false 且 is-share=false 时：
        // - 同设备登录会自动踢掉旧会话（互斥）
        // - 不同设备可以同时登录（如 web 和 app 同时在线）
        StpUtil.login(user.getId(), device);

        // 9. 记录登录日志
        log.info("用户登录成功: userId={}, username={}, device={}, ip={}, token={}",
                user.getId(), user.getUsername(), device, clientIp, StpUtil.getTokenValue());

        // 10. 返回 Token 信息
        LoginVO loginVO = new LoginVO();
        loginVO.setToken(StpUtil.getTokenValue());
        loginVO.setTokenExpire(StpUtil.getTokenTimeout());

        return Result.success(loginVO);
    }

    @Override
    public Result<Void> logout() {
        // 记录登出日志
        log.info("用户登出: userId={}", StpUtil.getLoginId());
        StpUtil.logout();
        return Result.success();
    }

    @Override
    public Result<UserVO> getUserInfo() {
        // 1. 获取当前登录用户ID
        Long userId = StpUtil.getLoginIdAsLong();

        // 2. 查询用户信息
        TUser user = userMapper.selectById(userId);
        if (user == null) {
            return Result.error("用户不存在");
        }

        // 3. 转换为 VO（不返回敏感信息）
        UserVO userVO = new UserVO();
        userVO.setId(user.getId());
        userVO.setUsername(user.getUsername());
        userVO.setNickname(user.getNickname());
        userVO.setAvatar(user.getAvatar());
        userVO.setEmail(user.getEmail());

        return Result.success(userVO);
    }

    @Override
    public Result<Void> register(RegisterDTO dto) {
        // 1. 检查用户名是否已存在
        Long count = userMapper.selectCount(
                new LambdaQueryWrapper<TUser>()
                        .eq(TUser::getUsername, dto.getUsername())
        );
        if (count > 0) {
            return Result.error("用户名已存在");
        }

        // 2. 创建用户（BCrypt 加密）
        TUser user = new TUser();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setEmail(dto.getEmail());
        user.setNickname(dto.getNickname() != null ? dto.getNickname() : dto.getUsername());
        user.setStatus(1);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());

        userMapper.insert(user);

        log.info("用户注册成功: username={}", dto.getUsername());

        return Result.success();
    }

    /**
     * 获取剩余登录尝试次数
     *
     * @param clientIp 客户端 IP
     * @return 剩余尝试次数
     */
    public int getRemainingAttempts(String clientIp) {
        return loginAttemptService.getRemainingAttempts(clientIp);
    }
}
