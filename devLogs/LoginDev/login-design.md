# 用户登录功能设计文档

## 1. 功能概述

使用 Sa-Token 实现轻量级用户登录认证系统，支持登录、登出、获取当前用户信息等基础功能。

## 2. 技术选型

| 组件 | 版本 | 说明 |
|------|------|------|
| Sa-Token | 1.39.0 | 轻量级权限认证框架 |
| Spring Boot | 4.0.6 | 基础框架 |
| Redis | - | Token 存储（项目已集成） |
| MyBatis-Plus | 3.5.15 | ORM 框架 |
| Java | 21 | 支持虚拟线程和 ScopedValue |

## 3. 虚拟线程与 ScopedValue 适配

### 3.1 问题背景

项目已开启虚拟线程（`spring.threads.virtual.enabled: true`），而 Sa-Token 默认使用 `ThreadLocal` 存储登录上下文。在虚拟线程环境下，`ThreadLocal` 存在以下问题：

1. **内存泄漏风险**：虚拟线程数量可能非常大（百万级别），每个虚拟线程的 `ThreadLocal` 副本会导致内存问题
2. **生命周期不匹配**：虚拟线程频繁创建和销毁，`ThreadLocal` 的清理机制可能不及时
3. **性能问题**：虚拟线程与 `ThreadLocal` 的设计理念存在冲突

### 3.2 解决方案：ScopedValue

**ScopedValue**（Java 21+ 引入，JEP 462）是替代 `ThreadLocal` 的新机制：

| 特性 | ThreadLocal | ScopedValue |
|------|-------------|-------------|
| 作用域 | 线程级别，手动 set/remove | 作用域内自动生命周期 |
| 虚拟线程支持 | 不友好，内存泄漏风险 | 原生支持虚拟线程 |
| 继承性 | 可继承（InheritableThreadLocal） | 可通过 `where().run()` 传播 |
| 性能 | 一般 | 更优（不可变，无竞态条件） |

### 3.3 Sa-Token 适配方案

Sa-Token 1.39.0+ 版本提供了对虚拟线程的兼容支持：

1. **自动适配**：Sa-Token 内部的 `SaThreadLocal` 会根据运行环境自动选择使用 `ThreadLocal` 或兼容方案
2. **配置方式**：在 `application.yml` 中配置启用虚拟线程支持
3. **Web 框架适配**：通过 `SaTokenContextForSpring` 适配器，优先从 `RequestContextHolder` 获取上下文

### 3.4 自定义用户上下文存储

为了在业务代码中方便地获取当前登录用户ID，我们使用 `ScopedValue` 实现自定义的用户上下文：

```java
package com.hhxs.novelagent.common;

/**
 * 用户上下文持有者
 * 使用 ScopedValue 替代 ThreadLocal，兼容虚拟线程环境
 */
public final class UserContextHolder {

    /**
     * 使用 ScopedValue 存储当前用户ID
     * ScopedValue 是 Java 21 引入的新特性，专为虚拟线程设计
     */
    private static final ScopedValue<Long> CURRENT_USER_ID = ScopedValue.newInstance();

    /**
     * 获取当前登录用户ID
     */
    public static Long getCurrentUserId() {
        return CURRENT_USER_ID.orElse(null);
    }

    /**
     * 在指定作用域内设置当前用户ID
     *
     * @param userId 用户ID
     * @param action 需要执行的操作
     */
    public static void runWithUser(Long userId, Runnable action) {
        ScopedValue.where(CURRENT_USER_ID, userId).run(action);
    }

    /**
     * 在指定作用域内执行并返回结果
     *
     * @param userId 用户ID
     * @param action 需要执行的操作
     * @return 操作结果
     */
    public static <T> T callWithUser(Long userId, java.util.concurrent.Callable<T> action) throws Exception {
        return ScopedValue.where(CURRENT_USER_ID, userId).call(action);
    }
}
```

### 3.5 拦截器自动设置用户上下文

创建拦截器，在请求处理前自动从 Sa-Token 获取用户ID并设置到 `ScopedValue`：

```java
package com.hhxs.novelagent.interceptor;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 用户上下文拦截器
 * 在请求处理前，从 Sa-Token 获取用户ID并设置到 ScopedValue
 */
@Component
public class UserContextInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 检查是否已登录
        if (StpUtil.isLogin()) {
            Long userId = StpUtil.getLoginIdAsLong();
            // 将用户ID设置到请求属性中，供后续使用
            request.setAttribute("currentUserId", userId);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 清理请求属性
        request.removeAttribute("currentUserId");
    }
}
```

### 3.6 Service 层使用示例

在 Service 层中，可以通过 `UserContextHolder` 获取当前用户ID：

```java
@Service
public class NovelServiceImpl implements INovelService {

    @Override
    public Result<NovelVO> createNovel(CreateNovelDTO dto) {
        // 获取当前登录用户ID（从 ScopedValue 中获取）
        Long userId = UserContextHolder.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        // 创建小说，关联用户
        Novel novel = new Novel();
        novel.setUserId(userId);
        novel.setTitle(dto.getTitle());
        // ... 其他字段

        return Result.success(novelVO);
    }
}
```

## 4. 数据库设计

## 3. 数据库设计

用户表 `t_user` 已存在，字段说明：

| 字段 | 类型 | 说明 |
|------|------|------|
| id | Long | 主键，自增 |
| username | String | 用户名，唯一 |
| password | String | 密码（BCrypt加密） |
| email | String | 邮箱 |
| nickname | String | 昵称 |
| avatar | String | 头像URL |
| status | Integer | 状态：0-禁用，1-启用 |
| extra | String | 扩展字段 |
| createTime | LocalDateTime | 创建时间 |
| updateTime | LocalDateTime | 更新时间 |

## 4. 接口设计

### 4.1 用户登录

```
POST /auth/login
```

**请求参数：**
```json
{
    "username": "string",
    "password": "string"
}
```

**响应结果：**
```json
{
    "code": 200,
    "message": "登录成功",
    "data": {
        "token": "xxxx-xxxx-xxxx",
        "tokenExpire": "2026-06-02 12:00:00"
    }
}
```

### 4.2 用户登出

```
POST /auth/logout
```

**响应结果：**
```json
{
    "code": 200,
    "message": "登出成功"
}
```

### 4.3 获取当前用户信息

```
GET /auth/userinfo
```

**响应结果：**
```json
{
    "code": 200,
    "data": {
        "id": 1,
        "username": "admin",
        "nickname": "管理员",
        "avatar": "https://xxx.com/avatar.jpg",
        "email": "admin@example.com"
    }
}
```

### 4.4 用户注册

```
POST /auth/register
```

**请求参数：**
```json
{
    "username": "string",
    "password": "string",
    "email": "string",
    "nickname": "string"
}
```

**响应结果：**
```json
{
    "code": 200,
    "message": "注册成功"
}
```

## 5. 代码结构

```
src/main/java/com/hhxs/novelagent/
├── config/
│   ├── SaTokenConfig.java          # Sa-Token配置类
│   └── WebMvcConfig.java           # Web MVC配置（注册拦截器）
├── controller/
│   └── AuthController.java         # 认证控制器
├── service/
│   ├── IAuthService.java           # 认证服务接口
│   └── impl/
│       └── AuthServiceImpl.java    # 认证服务实现
├── entity/
│   ├── po/
│   │   └── TUser.java              # 用户实体（已存在）
│   ├── dto/
│   │   ├── LoginDTO.java           # 登录请求DTO
│   │   └── RegisterDTO.java        # 注册请求DTO
│   └── vo/
│       ├── LoginVO.java            # 登录响应VO
│       └── UserVO.java             # 用户信息VO
├── common/
│   ├── Result.java                 # 统一响应封装
│   └── UserContextHolder.java      # 用户上下文（ScopedValue实现）
├── interceptor/
│   └── UserContextInterceptor.java # 用户上下文拦截器
└── exception/
    └── GlobalExceptionHandler.java # 全局异常处理
```

## 6. 实现步骤

### 6.1 添加依赖

在 `pom.xml` 中添加 Sa-Token 依赖（已添加）：

```xml
<!-- Sa-Token 权限认证 -->
<dependency>
    <groupId>cn.dev33</groupId>
    <artifactId>sa-token-spring-boot4-starter</artifactId>
    <version>1.39.0</version>
</dependency>

<!-- Sa-Token 整合 Redis （使用 jackson 序列化方式） -->
<dependency>
    <groupId>cn.dev33</groupId>
    <artifactId>sa-token-redis-jackson</artifactId>
    <version>1.39.0</version>
</dependency>
```

### 6.2 Sa-Token 配置

在 `application.yml` 中添加：

```yaml
# Sa-Token 配置
sa-token:
  # Token 名称（同时也是 Cookie 名称）
  token-name: Authorization
  # Token 有效期（秒），默认30天
  timeout: 2592000
  # Token 最低活跃频率（秒），超过此时间无操作则 Token 过期
  active-timeout: 7200
  # 是否允许同一账号多地同时登录
  is-concurrent: true
  # 在多人登录同一账号时，是否共用一个 Token
  is-share: false
  # Token 风格：uuid
  token-style: uuid
  # 是否输出操作日志
  is-log: true
```

### 6.3 JVM 参数配置

由于 `ScopedValue` 在 Java 21 中仍处于预览阶段，需要在启动时添加 `--enable-preview` 参数：

```bash
# Maven 启动
mvn spring-boot:run -Dspring-boot.run.jvmArguments="--enable-preview"

# 或者在 IDEA 中配置 VM Options
# Run Configuration -> VM Options: --enable-preview
```

### 6.4 核心代码实现

#### 6.4.1 统一响应封装 Result.java

```java
package com.hhxs.novelagent.common;

import lombok.Data;

/**
 * 统一响应结果封装
 */
@Data
public class Result<T> {
    private Integer code;
    private String message;
    private T data;

    public static <T> Result<T> success() {
        return success(null);
    }

    public static <T> Result<T> success(T data) {
        Result<T> result = new Result<>();
        result.setCode(200);
        result.setMessage("操作成功");
        result.setData(data);
        return result;
    }

    public static <T> Result<T> error(String message) {
        return error(500, message);
    }

    public static <T> Result<T> error(Integer code, String message) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMessage(message);
        return result;
    }
}
```

#### 6.4.2 用户上下文持有者 UserContextHolder.java

```java
package com.hhxs.novelagent.common;

/**
 * 用户上下文持有者
 * 使用 ScopedValue 替代 ThreadLocal，兼容虚拟线程环境
 */
public final class UserContextHolder {

    /**
     * 使用 ScopedValue 存储当前用户ID
     * ScopedValue 是 Java 21 引入的新特性，专为虚拟线程设计
     */
    private static final ScopedValue<Long> CURRENT_USER_ID = ScopedValue.newInstance();

    /**
     * 获取当前登录用户ID
     */
    public static Long getCurrentUserId() {
        return CURRENT_USER_ID.orElse(null);
    }

    /**
     * 在指定作用域内设置当前用户ID
     *
     * @param userId 用户ID
     * @param action 需要执行的操作
     */
    public static void runWithUser(Long userId, Runnable action) {
        ScopedValue.where(CURRENT_USER_ID, userId).run(action);
    }

    /**
     * 在指定作用域内执行并返回结果
     *
     * @param userId 用户ID
     * @param action 需要执行的操作
     * @return 操作结果
     */
    public static <T> T callWithUser(Long userId, java.util.concurrent.Callable<T> action) throws Exception {
        return ScopedValue.where(CURRENT_USER_ID, userId).call(action);
    }
}
```

#### 6.4.3 用户上下文拦截器 UserContextInterceptor.java

```java
package com.hhxs.novelagent.interceptor;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 用户上下文拦截器
 * 在请求处理前，从 Sa-Token 获取用户ID并设置到请求属性中
 * 注意：由于 ScopedValue 的特性，这里使用请求属性存储，由 Controller 层负责设置到 ScopedValue
 */
@Component
public class UserContextInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 检查是否已登录
        if (StpUtil.isLogin()) {
            Long userId = StpUtil.getLoginIdAsLong();
            // 将用户ID设置到请求属性中，供后续使用
            request.setAttribute("currentUserId", userId);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 清理请求属性
        request.removeAttribute("currentUserId");
    }
}
```

#### 6.4.4 Web MVC 配置 WebMvcConfig.java

```java
package com.hhxs.novelagent.config;

import com.hhxs.novelagent.modules.login.interceptor.UserContextInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final UserContextInterceptor userContextInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 注册用户上下文拦截器
        registry.addInterceptor(userContextInterceptor)
                .addPathPatterns("/api/**")  // 拦截 /api/** 路径
                .excludePathPatterns("/auth/**");  // 排除认证接口
    }
}
```

#### 6.4.5 登录请求 DTO

```java
package com.hhxs.novelagent.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 登录请求DTO
 */
@Data
public class LoginDTO {
    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;
}
```

#### 6.4.6 注册请求 DTO

```java
package com.hhxs.novelagent.entity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册请求DTO
 */
@Data
public class RegisterDTO {
    @NotBlank(message = "用户名不能为空")
    @Size(min = 4, max = 20, message = "用户名长度4-20个字符")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度6-20个字符")
    private String password;

    @Email(message = "邮箱格式不正确")
    private String email;

    private String nickname;
}
```

#### 6.4.7 认证控制器 AuthController.java

```java
package com.hhxs.novelagent.controller;

import com.hhxs.novelagent.common.constants.Result;
import com.hhxs.novelagent.modules.login.entity.dto.LoginDTO;
import com.hhxs.novelagent.modules.login.entity.vo.LoginVO;
import com.hhxs.novelagent.modules.login.entity.vo.UserVO;
import com.hhxs.novelagent.modules.login.service.IAuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 认证控制器
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final IAuthService authService;

    /**
     * 用户登录
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto) {
        return authService.login(dto);
    }

    /**
     * 用户登出
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        return authService.logout();
    }

    /**
     * 获取当前用户信息
     */
    @GetMapping("/userinfo")
    public Result<UserVO> getUserInfo() {
        return authService.getUserInfo();
    }

    /**
     * 用户注册
     */
    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody com.hhxs.novelagent.modules.login.entity.dto.RegisterDTO dto) {
        return authService.register(dto);
    }
}
```

#### 6.4.8 认证服务接口 IAuthService.java

```java
package com.hhxs.novelagent.service;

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
     */
    com.hhxs.novelagent.common.constants.Result<LoginVO> login(LoginDTO dto);

    /**
     * 用户登出
     */
    com.hhxs.novelagent.common.constants.Result<Void> logout();

    /**
     * 获取当前用户信息
     */
    com.hhxs.novelagent.common.constants.Result<UserVO> getUserInfo();

    /**
     * 用户注册
     */
    com.hhxs.novelagent.common.constants.Result<Void> register(RegisterDTO dto);
}
```

#### 6.4.9 认证服务实现 AuthServiceImpl.java

```java
package com.hhxs.novelagent.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hhxs.novelagent.common.constants.Result;
import com.hhxs.novelagent.modules.login.entity.dto.RegisterDTO;
import com.hhxs.novelagent.modules.login.entity.po.TUser;
import com.hhxs.novelagent.modules.login.entity.vo.LoginVO;
import com.hhxs.novelagent.modules.login.entity.vo.UserVO;
import com.hhxs.novelagent.modules.login.mapper.TUserMapper;
import com.hhxs.novelagent.modules.login.service.IAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.time.LocalDateTime;

/**
 * 认证服务实现类
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements IAuthService {

    private final TUserMapper userMapper;

    @Override
    public com.hhxs.novelagent.common.constants.Result<LoginVO> login(com.hhxs.novelagent.modules.login.entity.dto.LoginDTO dto) {
        // 1. 根据用户名查询用户
        TUser user = userMapper.selectOne(
                new LambdaQueryWrapper<TUser>()
                        .eq(TUser::getUsername, dto.getUsername())
        );

        // 2. 用户不存在
        if (user == null) {
            return com.hhxs.novelagent.common.constants.Result.error("用户名或密码错误");
        }

        // 3. 密码校验（MD5加密对比）
        String encryptPassword = encryptPassword(dto.getPassword());
        if (!encryptPassword.equals(user.getPassword())) {
            return Result.error("用户名或密码错误");
        }

        // 4. 检查用户状态
        if (user.getStatus() != 1) {
            return Result.error("账号已被禁用");
        }

        // 5. Sa-Token 登录，传入用户ID
        StpUtil.login(user.getId());

        // 6. 返回 Token 信息
        com.hhxs.novelagent.modules.login.entity.vo.LoginVO loginVO = new LoginVO();
        loginVO.setToken(StpUtil.getTokenValue());
        loginVO.setTokenExpire(StpUtil.getTokenTimeout());

        return Result.success(loginVO);
    }

    @Override
    public Result<Void> logout() {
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

        // 3. 转换为 VO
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

        // 2. 创建用户
        TUser user = new TUser();
        user.setUsername(dto.getUsername());
        user.setPassword(encryptPassword(dto.getPassword()));
        user.setEmail(dto.getEmail());
        user.setNickname(dto.getNickname() != null ? dto.getNickname() : dto.getUsername());
        user.setStatus(1);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());

        userMapper.insert(user);

        return com.hhxs.novelagent.common.constants.Result.success();
    }

    /**
     * 密码加密（使用MD5）
     */
    private String encryptPassword(String password) {
        return DigestUtils.md5DigestAsHex(password.getBytes());
    }
}
```

#### 6.4.10 VO 类

```java
package com.hhxs.novelagent.entity.vo;

import lombok.Data;

/**
 * 登录响应VO
 */
@Data
public class LoginVO {
    private String token;
    private Long tokenExpire;
}
```

```java
package com.hhxs.novelagent.entity.vo;

import lombok.Data;

/**
 * 用户信息VO
 */
@Data
public class UserVO {
    private Long id;
    private String username;
    private String nickname;
    private String avatar;
    private String email;
}
```

#### 6.4.11 全局异常处理 GlobalExceptionHandler.java

```java
package com.hhxs.novelagent.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import com.hhxs.novelagent.common.constants.Result;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 未登录异常
     */
    @ExceptionHandler(NotLoginException.class)
    public com.hhxs.novelagent.common.constants.Result<Void> handleNotLoginException(NotLoginException e) {
        return com.hhxs.novelagent.common.constants.Result.error(401, "请先登录");
    }

    /**
     * 无权限异常
     */
    @ExceptionHandler(NotPermissionException.class)
    public com.hhxs.novelagent.common.constants.Result<Void> handleNotPermissionException(NotPermissionException e) {
        return com.hhxs.novelagent.common.constants.Result.error(403, "无权限访问");
    }

    /**
     * 参数校验异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getAllErrors().get(0).getDefaultMessage();
        return com.hhxs.novelagent.common.constants.Result.error(400, message);
    }

    /**
     * 其他异常
     */
    @ExceptionHandler(Exception.class)
    public com.hhxs.novelagent.common.constants.Result<Void> handleException(Exception e) {
        e.printStackTrace();
        return Result.error("系统异常，请稍后重试");
    }
}
```

## 7. 使用方式

### 7.1 前端调用示例

```javascript
// 登录
const login = async (username, password) => {
    const res = await fetch('/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password })
    });
    const data = await res.json();
    if (data.code === 200) {
        localStorage.setItem('token', data.data.token);
    }
    return data;
};

// 获取用户信息
const getUserInfo = async () => {
    const res = await fetch('/auth/userinfo', {
        headers: { 'Authorization': localStorage.getItem('token') }
    });
    return await res.json();
};

// 登出
const logout = async () => {
    const res = await fetch('/auth/logout', {
        method: 'POST',
        headers: { 'Authorization': localStorage.getItem('token') }
    });
    localStorage.removeItem('token');
    return await res.json();
};
```

### 7.2 接口鉴权注解

```java
// 登录校验
@SaCheckLogin
@GetMapping("/api/user/profile")
public Result<UserVO> getProfile() {
    // 只有登录用户才能访问
}

// 权限校验
@SaCheckPermission("user:delete")
@DeleteMapping("/api/user/{id}")
public Result<Void> deleteUser(@PathVariable Long id) {
    // 只有拥有 user:delete 权限的用户才能访问
}

// 角色校验
@SaCheckRole("admin")
@GetMapping("/api/admin/users")
public Result<List<UserVO>> getAllUsers() {
    // 只有 admin 角色才能访问
}
```

### 7.3 在业务代码中使用 UserContextHolder

```java
@Service
public class NovelServiceImpl implements INovelService {

    /**
     * 创建小说
     * 使用 UserContextHolder 获取当前登录用户ID
     */
    @Override
    public Result<NovelVO> createNovel(CreateNovelDTO dto) {
        // 从 ScopedValue 中获取当前用户ID
        Long userId = UserContextHolder.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        // 创建小说，关联用户
        Novel novel = new Novel();
        novel.setUserId(userId);
        novel.setTitle(dto.getTitle());
        // ... 其他字段

        return Result.success(novelVO);
    }
}
```

### 7.4 在 Controller 中使用 ScopedValue 包装业务逻辑

如果需要在 Controller 层直接使用 ScopedValue，可以这样包装：

```java
@RestController
@RequestMapping("/api/novel")
@RequiredArgsConstructor
public class NovelController {

    private final INovelService novelService;

    /**
     * 创建小说
     * 使用 ScopedValue 包装业务逻辑，确保用户上下文正确传递
     */
    @SaCheckLogin
    @PostMapping("/create")
    public Result<NovelVO> createNovel(@Valid @RequestBody CreateNovelDTO dto) {
        Long userId = StpUtil.getLoginIdAsLong();

        // 使用 ScopedValue 包装业务逻辑
        try {
            NovelVO result = UserContextHolder.callWithUser(userId, () -> {
                return novelService.createNovel(dto).getData();
            });
            return Result.success(result);
        } catch (Exception e) {
            return Result.error("创建失败：" + e.getMessage());
        }
    }
}
```

## 8. 安全建议

1. **密码加密**：生产环境建议使用 BCrypt 替代 MD5
2. **HTTPS**：生产环境必须使用 HTTPS
3. **限流**：登录接口建议添加限流，防止暴力破解
4. **日志**：记录登录日志，便于审计

## 9. ScopedValue 注意事项

### 9.1 生命周期管理

- `ScopedValue` 的作用域由 `where().run()` 或 `where().call()` 确定
- 在 `run()` 或 `call()` 方法结束后，`ScopedValue` 自动失效
- 不需要手动清理，避免了 `ThreadLocal` 的内存泄漏问题

### 9.2 虚拟线程兼容性

- `ScopedValue` 专为虚拟线程设计，在虚拟线程环境下性能更优
- 不同于 `ThreadLocal`，`ScopedValue` 不会在虚拟线程池中累积

### 9.3 使用限制

- `ScopedValue` 是不可变的，一旦设置不能修改
- 只能在 `run()` 或 `call()` 的作用域内访问
- 子作用域可以覆盖父作用域的值

### 9.4 最佳实践

```java
// ✅ 推荐：使用 ScopedValue 包装整个业务逻辑
UserContextHolder.runWithUser(userId, () -> {
    // 在这个作用域内可以安全地获取用户ID
    Long currentUserId = UserContextHolder.getCurrentUserId();
    // ... 业务逻辑
});

// ❌ 不推荐：在 ScopedValue 作用域外访问
Long userId = UserContextHolder.getCurrentUserId();  // 返回 null

// ✅ 推荐：在 Service 层直接使用
@Service
public class MyServiceImpl {
    public void doSomething() {
        Long userId = UserContextHolder.getCurrentUserId();
        if (userId != null) {
            // 处理已登录用户的逻辑
        }
    }
}
```

## 10. 后续扩展

- [ ] 手机号登录
- [ ] 邮箱验证码登录
- [ ] OAuth2 第三方登录
- [ ] 记住我功能
- [ ] 登录日志记录

## 11. 参考资料

- [Sa-Token 官方文档](https://sa-token.cc)
- [Sa-Token GitHub](https://github.com/dromara/sa-token)
- [JEP 462: Scoped Values (Incubator)](https://openjdk.org/jeps/462)
- [Spring Boot Virtual Threads](https://spring.io/blog/2023/09/22/virtual-threads-and-spring-boot-3-2)
