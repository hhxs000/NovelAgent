package com.hhxs.novelagent.common.constants;

import java.lang.ScopedValue;
import java.util.concurrent.Callable;

/**
 * 用户上下文持有者
 * 使用 ScopedValue 替代 ThreadLocal，兼容虚拟线程环境
 * ScopedValue 是 Java 21 引入的新特性，专为虚拟线程设计
 */
public final class UserContextHolder {

    /**
     * 使用 ScopedValue 存储当前用户ID
     * ScopedValue 是 Java 21 引入的新特性，专为虚拟线程设计
     */
    private static final ScopedValue<Long> CURRENT_USER_ID = ScopedValue.newInstance();

    private UserContextHolder() {
        // 私有构造函数，防止实例化
    }

    /**
     * 获取当前登录用户ID
     *
     * @return 用户ID，如果未登录则返回null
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
     * @throws Exception 执行过程中可能抛出的异常
     */
    public static <T> T callWithUser(Long userId, Callable<T> action) throws Exception {
        return ScopedValue.where(CURRENT_USER_ID, userId).call(action);
    }
}
