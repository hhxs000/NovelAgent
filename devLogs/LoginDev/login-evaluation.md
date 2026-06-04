# 登录功能实现评估报告

**评估日期**: 2026-06-02
**评估范围**: 安全性、基础登录链路完整性
**评估状态**: 已发现关键安全问题

---

## 一、安全性评估

### 1.1 密码安全

#### 问题描述
当前使用 **MD5** 进行密码加密，这是一个严重的安全隐患：

```java
// 当前实现 (AuthServiceImpl.java:141-143)
private String encryptPassword(String password) {
    return DigestUtils.md5DigestAsHex(password.getBytes());
}
```

#### 风险分析

| 风险项 | 严重程度 | 说明 |
|--------|----------|------|
| 彩虹表攻击 | **高** | MD5 哈希值可被预先计算的彩虹表快速破解 |
| 碰撞攻击 | **高** | MD5 已被证明存在碰撞漏洞 |
| 无盐值保护 | **高** | 相同密码产生相同哈希，批量破解效率高 |
| 计算速度过快 | **中** | MD5 设计初衷是快速计算，不适合密码场景 |

#### 修复建议
**立即升级到 BCrypt**：

```java
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

// 加密
private String encryptPassword(String password) {
    return passwordEncoder.encode(password);
}

// 验证
private boolean verifyPassword(String rawPassword, String encodedPassword) {
    return passwordEncoder.matches(rawPassword, encodedPassword);
}
```

**BCrypt 优势**：
- 内置盐值（自动随机生成）
- 可配置计算强度（cost factor）
- 专为密码存储设计
- 抗彩虹表攻击

---

### 1.2 防暴力破解

#### 问题描述
当前实现**完全没有**防暴力破解机制：

```java
// 当前实现 - 每次请求都直接查询数据库验证
public Result<LoginVO> login(LoginDTO dto) {
    TUser user = userMapper.selectOne(...);
    if (user == null) {
        return Result.error("用户名或密码错误");
    }
    // 没有任何频率限制
}
```

#### 风险分析

| 攻击方式 | 可能性 | 影响 |
|----------|--------|------|
| 暴力破解密码 | **高** | 可无限次尝试，无任何限制 |
| 撞库攻击 | **高** | 使用泄露的密码库批量尝试 |
| 用户枚举 | **中** | 可通过响应差异判断用户是否存在 |
| 账户锁定攻击 | **中** | 攻击者可故意锁定合法用户账户 |

#### 修复建议

**方案一：基于 IP 的频率限制（推荐）**

```java
@Component
@RequiredArgsConstructor
public class LoginAttemptService {

    private final RedisTemplate<String, String> redisTemplate;

    private static final int MAX_ATTEMPTS = 5;
    private static final int LOCK_DURATION_MINUTES = 15;

    /**
     * 检查登录尝试次数
     * @param ip 客户端IP
     * @return 是否被锁定
     */
    public boolean isLocked(String ip) {
        String key = "login:attempts:" + ip;
        String attempts = redisTemplate.opsForValue().get(key);
        return attempts != null && Integer.parseInt(attempts) >= MAX_ATTEMPTS;
    }

    /**
     * 记录登录失败
     * @param ip 客户端IP
     */
    public void loginFailed(String ip) {
        String key = "login:attempts:" + ip;
        redisTemplate.opsForValue().increment(key);
        redisTemplate.expire(key, LOCK_DURATION_MINUTES, TimeUnit.MINUTES);
    }

    /**
     * 登录成功后清除尝试次数
     * @param ip 客户端IP
     */
    public void loginSucceeded(String ip) {
        String key = "login:attempts:" + ip;
        redisTemplate.delete(key);
    }
}
```

**方案二：图形验证码**

在连续失败 3 次后要求输入图形验证码。

**方案三：账户锁定**

```java
// 基于用户的锁定机制
private static final int MAX_USER_ATTEMPTS = 10;
private static final int USER_LOCK_DURATION_HOURS = 2;

public boolean isUserLocked(String username) {
    String key = "login:user:lock:" + username;
    return Boolean.TRUE.equals(redisTemplate.hasKey(key));
}
```

---

### 1.3 输入防护

#### 已实现的防护

✅ **参数校验**（使用 Jakarta Validation）：
```java
@NotBlank(message = "用户名不能为空")
private String username;

@NotBlank(message = "密码不能为空")
private String password;
```

✅ **SQL 注入防护**（使用 MyBatis-Plus 参数化查询）：
```java
TUser user = userMapper.selectOne(
    new LambdaQueryWrapper<TUser>()
        .eq(TUser::getUsername, dto.getUsername())  // 参数化查询，防SQL注入
);
```

#### 存在的问题

❌ **缺少输入长度限制**：
```java
// 当前 DTO 没有限制长度
@NotBlank(message = "用户名不能为空")
private String username;  // 可以传入超长字符串
```

❌ **缺少特殊字符过滤**：
- 未对用户名中的特殊字符进行处理
- 可能存在 XSS 风险（虽然主要是后端 API，但仍需防护）

#### 修复建议

```java
@Data
@Schema(description = "登录请求参数")
public class LoginDTO {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 4, max = 20, message = "用户名长度4-20个字符")
    @Pattern(regexp = "^[a-zA-Z0-9_]+$", message = "用户名只能包含字母、数字和下划线")
    @Schema(description = "用户名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 50, message = "密码长度6-50个字符")
    @Schema(description = "密码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String password;

    // ...
}
```

---

## 二、基础登录链路评估

### 2.1 登录流程

#### 流程图

```
用户提交登录请求
    ↓
参数校验（@Valid）
    ↓
查询用户（按用户名）
    ↓
用户存在？ → 否 → 返回"用户名或密码错误"
    ↓ 是
密码验证（MD5）
    ↓
密码正确？ → 否 → 返回"用户名或密码错误"
    ↓ 是
检查用户状态
    ↓
用户启用？ → 否 → 返回"账号已被禁用"
    ↓ 是
Sa-Token 登录（生成 Token）
    ↓
返回 Token 信息
```

#### 评估结果

| 检查项 | 状态 | 说明 |
|--------|------|------|
| 参数校验 | ✅ 完整 | 使用 @Valid + Jakarta Validation |
| 用户查询 | ✅ 正确 | 参数化查询，防 SQL 注入 |
| 密码验证 | ⚠️ 需改进 | 使用 MD5，需升级 BCrypt |
| 用户状态检查 | ✅ 完整 | 检查 status 字段 |
| Token 生成 | ✅ 正确 | 使用 Sa-Token 生成 UUID Token |
| 同端互斥 | ✅ 已实现 | 通过 device 参数区分设备 |
| 日志记录 | ✅ 完整 | 记录登录成功日志 |

---

### 2.2 登出流程

#### 实现代码

```java
@Override
public Result<Void> logout() {
    log.info("用户登出: userId={}", StpUtil.getLoginId());
    StpUtil.logout();
    return Result.success();
}
```

#### 评估结果

| 检查项 | 状态 | 说明 |
|--------|------|------|
| Token 失效 | ✅ 正确 | Sa-Token 会自动清除 Redis 中的会话 |
| 日志记录 | ✅ 完整 | 记录登出日志 |
| 异常处理 | ✅ 完整 | 未登录时调用会抛出 NotLoginException |

---

### 2.3 获取用户信息

#### 实现代码

```java
@Override
public Result<UserVO> getUserInfo() {
    Long userId = StpUtil.getLoginIdAsLong();
    TUser user = userMapper.selectById(userId);
    if (user == null) {
        return Result.error("用户不存在");
    }
    // 转换为 VO（不返回敏感信息）
    UserVO userVO = new UserVO();
    userVO.setId(user.getId());
    userVO.setUsername(user.getUsername());
    userVO.setNickname(user.getNickname());
    userVO.setAvatar(user.getAvatar());
    userVO.setEmail(user.getEmail());
    return Result.success(userVO);
}
```

#### 评估结果

| 检查项 | 状态 | 说明 |
|--------|------|------|
| 身份验证 | ✅ 正确 | 通过 Sa-Token 获取当前用户 ID |
| 用户存在性检查 | ✅ 完整 | 检查用户是否被删除 |
| 敏感信息过滤 | ✅ 正确 | 不返回密码字段 |
| 缺失项 | ⚠️ 建议 | 建议添加缓存，减少数据库查询 |

---

### 2.4 注册流程

#### 实现代码

```java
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
    // ...
    userMapper.insert(user);
    return Result.success();
}
```

#### 评估结果

| 检查项 | 状态 | 说明 |
|--------|------|------|
| 用户名唯一性检查 | ✅ 完整 | 注册前检查用户名是否已存在 |
| 密码加密 | ⚠️ 需改进 | 使用 MD5，需升级 BCrypt |
| 输入校验 | ✅ 完整 | RegisterDTO 有长度和格式限制 |
| 邮箱校验 | ✅ 完整 | 使用 @Email 注解 |
| 缺失项 | ⚠️ 建议 | 建议添加邮箱验证流程 |

---

### 2.5 异常处理

#### 评估结果

| 异常类型 | 处理状态 | 说明 |
|----------|----------|------|
| NotLoginException | ✅ 完整 | 区分多种情况（Token缺失/无效/过期/被踢） |
| NotPermissionException | ✅ 完整 | 返回 403 无权限 |
| MethodArgumentNotValidException | ✅ 完整 | 返回参数校验错误 |
| BE_REPLACED | ✅ 完整 | 处理同端互斥被踢下线 |
| KICK_OUT | ✅ 完整 | 处理管理员踢人下线 |

---

## 三、整体评估总结

### 3.1 评分

| 评估维度 | 当前评分 | 目标评分 | 差距 |
|----------|----------|----------|------|
| 密码安全 | 2/10 | 9/10 | **严重不足** |
| 防暴力破解 | 1/10 | 8/10 | **严重不足** |
| 输入防护 | 6/10 | 8/10 | 需要改进 |
| 登录流程 | 8/10 | 9/10 | 基本完整 |
| 异常处理 | 9/10 | 9/10 | 完整 |

### 3.2 优先级排序

#### 🔴 紧急修复（P0）

1. **升级密码加密算法**
   - 从 MD5 升级到 BCrypt
   - 需要编写数据迁移脚本，将现有 MD5 哈希转换为 BCrypt
   - 预计工作量：2-4 小时

2. **实现防暴力破解机制**
   - 基于 IP 的登录频率限制
   - 连续失败后锁定账户
   - 预计工作量：4-6 小时

#### 🟡 建议改进（P1）

3. **增强输入校验**
   - 添加用户名长度和字符限制
   - 添加密码长度限制
   - 预计工作量：1 小时

4. **添加登录日志表**
   - 记录登录 IP、设备、时间
   - 便于安全审计
   - 预计工作量：2-3 小时

#### 🟢 可选优化（P2）

5. **添加图形验证码**
6. **实现记住我功能**
7. **添加用户信息缓存**

---

## 四、修复方案示例

### 4.1 BCrypt 集成

**步骤一：添加依赖**

```xml
<dependency>
    <groupId>org.springframework.security</groupId>
    <artifactId>spring-security-crypto</artifactId>
</dependency>
```

**步骤二：创建密码加密工具类**

```java
@Component
public class PasswordEncoder {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    /**
     * 加密密码
     * @param rawPassword 原始密码
     * @return 加密后的密码
     */
    public String encode(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    /**
     * 验证密码
     * @param rawPassword 原始密码
     * @param encodedPassword 加密后的密码
     * @return 是否匹配
     */
    public boolean matches(String rawPassword, String encodedPassword) {
        return encoder.matches(rawPassword, encodedPassword);
    }
}
```

**步骤三：修改 AuthServiceImpl**

```java
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements IAuthService {

    private final TUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public Result<LoginVO> login(LoginDTO dto) {
        // ...

        // 3. 密码校验（BCrypt）
        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            return Result.error("用户名或密码错误");
        }

        // ...
    }

    @Override
    public Result<Void> register(RegisterDTO dto) {
        // ...

        // 2. 创建用户
        TUser user = new TUser();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));  // BCrypt 加密
        // ...
    }
}
```

---

### 4.2 防暴力破解实现

**步骤一：创建登录限制服务**

```java
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    private final RedisTemplate<String, String> redisTemplate;

    /** 最大尝试次数 */
    private static final int MAX_ATTEMPTS = 5;

    /** 锁定时间（分钟） */
    private static final int LOCK_DURATION_MINUTES = 15;

    /**
     * 检查 IP 是否被锁定
     * @param ip 客户端 IP
     * @return 是否被锁定
     */
    public boolean isLocked(String ip) {
        String key = buildKey(ip);
        String attempts = redisTemplate.opsForValue().get(key);
        return attempts != null && Integer.parseInt(attempts) >= MAX_ATTEMPTS;
    }

    /**
     * 记录登录失败
     * @param ip 客户端 IP
     */
    public void loginFailed(String ip) {
        String key = buildKey(ip);
        Long attempts = redisTemplate.opsForValue().increment(key);
        if (attempts != null && attempts == 1) {
            // 首次失败，设置过期时间
            redisTemplate.expire(key, LOCK_DURATION_MINUTES, TimeUnit.MINUTES);
        }
        log.warn("登录失败: ip={}, attempts={}", ip, attempts);
    }

    /**
     * 登录成功后清除尝试次数
     * @param ip 客户端 IP
     */
    public void loginSucceeded(String ip) {
        String key = buildKey(ip);
        redisTemplate.delete(key);
    }

    /**
     * 获取剩余尝试次数
     * @param ip 客户端 IP
     * @return 剩余尝试次数
     */
    public int getRemainingAttempts(String ip) {
        String key = buildKey(ip);
        String attempts = redisTemplate.opsForValue().get(key);
        if (attempts == null) {
            return MAX_ATTEMPTS;
        }
        return Math.max(0, MAX_ATTEMPTS - Integer.parseInt(attempts));
    }

    private String buildKey(String ip) {
        return "login:attempts:" + ip;
    }
}
```

**步骤二：修改 AuthServiceImpl**

```java
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements IAuthService {

    private final TUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;

    @Override
    public Result<LoginVO> login(LoginDTO dto, String clientIp) {
        // 1. 检查 IP 是否被锁定
        if (loginAttemptService.isLocked(clientIp)) {
            log.warn("IP 被锁定: ip={}", clientIp);
            return Result.error(429, "登录尝试次数过多，请15分钟后再试");
        }

        // 2. 根据用户名查询用户
        TUser user = userMapper.selectOne(...);

        // 3. 用户不存在
        if (user == null) {
            loginAttemptService.loginFailed(clientIp);
            return Result.error("用户名或密码错误");
        }

        // 4. 密码校验
        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            loginAttemptService.loginFailed(clientIp);
            return Result.error("用户名或密码错误");
        }

        // 5. 登录成功，清除尝试次数
        loginAttemptService.loginSucceeded(clientIp);

        // ... 后续逻辑
    }
}
```

**步骤三：修改 Controller 获取客户端 IP**

```java
@PostMapping("/login")
public Result<LoginVO> login(
        @Valid @RequestBody LoginDTO dto,
        HttpServletRequest request) {
    // 获取客户端真实 IP
    String clientIp = getClientIp(request);
    return authService.login(dto, clientIp);
}

private String getClientIp(HttpServletRequest request) {
    String ip = request.getHeader("X-Forwarded-For");
    if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
        ip = request.getHeader("Proxy-Client-IP");
    }
    if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
        ip = request.getHeader("WL-Proxy-Client-IP");
    }
    if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
        ip = request.getHeader("X-Real-IP");
    }
    if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
        ip = request.getRemoteAddr();
    }
    // 多个代理时取第一个
    if (ip != null && ip.contains(",")) {
        ip = ip.split(",")[0].trim();
    }
    return ip;
}
```

---

## 五、测试建议

### 5.1 安全测试用例

```java
@SpringBootTest
class LoginSecurityTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Test
    @DisplayName("测试密码加密强度")
    void testPasswordEncryption() {
        String password = "testPassword123";
        String encoded = passwordEncoder.encode(password);

        // BCrypt 哈希应该以 $2a$ 或 $2b$ 开头
        assertTrue(encoded.startsWith("$2a$") || encoded.startsWith("$2b$"));

        // 验证密码匹配
        assertTrue(passwordEncoder.matches(password, encoded));

        // 相同密码应该产生不同的哈希（因为盐值不同）
        String encoded2 = passwordEncoder.encode(password);
        assertNotEquals(encoded, encoded2);
    }

    @Test
    @DisplayName("测试防暴力破解 - IP 锁定")
    void testBruteForceProtection() {
        String ip = "192.168.1.100";

        // 连续失败 5 次
        for (int i = 0; i < 5; i++) {
            loginAttemptService.loginFailed(ip);
        }

        // 第 6 次应该被锁定
        assertTrue(loginAttemptService.isLocked(ip));
    }

    @Test
    @DisplayName("测试防暴力破解 - 成功后清除")
    void testLoginSuccessClearsAttempts() {
        String ip = "192.168.1.101";

        // 失败 3 次
        for (int i = 0; i < 3; i++) {
            loginAttemptService.loginFailed(ip);
        }

        // 登录成功
        loginAttemptService.loginSucceeded(ip);

        // 尝试次数应该被清除
        assertFalse(loginAttemptService.isLocked(ip));
        assertEquals(5, loginAttemptService.getRemainingAttempts(ip));
    }
}
```

### 5.2 输入校验测试用例

```java
@SpringBootTest
class LoginValidationTest {

    @Test
    @DisplayName("测试用户名长度限制")
    void testUsernameLengthLimit() {
        // 用户名太短
        LoginDTO dto1 = new LoginDTO();
        dto1.setUsername("ab");  // 少于 4 个字符
        dto1.setPassword("password123");

        Set<ConstraintViolation<LoginDTO>> violations = validator.validate(dto1);
        assertFalse(violations.isEmpty());

        // 用户名太长
        LoginDTO dto2 = new LoginDTO();
        dto2.setUsername("a".repeat(21));  // 超过 20 个字符
        dto2.setPassword("password123");

        violations = validator.validate(dto2);
        assertFalse(violations.isEmpty());
    }

    @Test
    @DisplayName("测试用户名字符限制")
    void testUsernameCharacterLimit() {
        // 包含特殊字符
        LoginDTO dto = new LoginDTO();
        dto.setUsername("user@name!");
        dto.setPassword("password123");

        Set<ConstraintViolation<LoginDTO>> violations = validator.validate(dto);
        assertFalse(violations.isEmpty());
    }
}
```

---

## 六、结论

### 当前状态
登录功能的**基础链路完整**，实现了登录、登出、获取用户信息、注册等核心功能，异常处理也比较完善。

### 主要问题
1. **密码安全**：使用 MD5 加密，存在严重安全隐患
2. **防暴力破解**：完全没有实现，存在被攻击风险
3. **输入校验**：缺少长度和字符限制

### 建议行动
1. **立即**（P0）：升级密码加密算法到 BCrypt
2. **尽快**（P0）：实现基于 IP 的登录频率限制
3. **计划内**（P1）：增强输入校验规则

### 预计工作量
- P0 修复：6-10 小时
- P1 改进：3-4 小时
- P2 优化：8-12 小时

---

## 七、修复后二次评估（2026-06-02）

### 7.1 问题修复状态

| 问题 | 状态 | 说明 |
|------|------|------|
| MD5 密码加密 | ✅ 已修复 | 升级为 BCrypt，使用自定义 `PasswordEncoder` 类 |
| 无防暴力破解 | ✅ 已修复 | 实现 `LoginAttemptService`，5次失败锁定30分钟 |
| 输入校验不足 | ✅ 已修复 | 添加 `@Size`、`@Pattern` 注解限制输入 |

### 7.2 修复后评分

| 评估维度 | 修复前 | 修复后 | 目标 |
|----------|--------|--------|------|
| 密码安全 | 2/10 | **9/10** | 9/10 ✅ |
| 防暴力破解 | 1/10 | **8/10** | 8/10 ✅ |
| 输入防护 | 6/10 | **9/10** | 8/10 ✅ |
| 登录流程 | 8/10 | **9/10** | 9/10 ✅ |
| 异常处理 | 9/10 | **9/10** | 9/10 ✅ |

### 7.3 改进亮点

1. **BCrypt 密码加密**
   - 内置盐值，每次加密结果不同
   - 抗彩虹表攻击

2. **IP 频率限制**
   - Redis 存储尝试次数
   - 5次失败锁定30分钟
   - 成功登录后自动清除

3. **输入校验增强**
   - 用户名：4-20字符，仅允许字母数字下划线
   - 密码：6-50字符
   - 设备标识：仅允许 web/app/mini

### 7.4 遗留建议（低优先级）

- [ ] 添加图形验证码（连续失败3次后触发）
- [ ] 添加登录日志表（便于审计）
- [ ] 用户信息缓存（减少数据库查询）

---

**结论**: P0 安全问题已全部修复，登录功能安全性达到生产标准。

**评估人**: Claude
**评估日期**: 2026-06-02
