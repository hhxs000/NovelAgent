package com.hhxs.novelagent.common.exception;

/**
 * 业务异常抽象基类
 * <p>所有业务异常均应继承此类，而非直接使用 {@link RuntimeException}。
 * 每个子类需实现 {@link #getHttpStatus()} 返回对应的 HTTP 状态码，
 * 由 {@link GlobalExceptionHandler} 统一处理。</p>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
public abstract class BusinessException extends RuntimeException {

    /**
     * 构造业务异常
     *
     * @param message 用户可读的错误描述
     */
    public BusinessException(String message) {
        super(message);
    }

    /**
     * 构造业务异常（含原因）
     *
     * @param message 用户可读的错误描述
     * @param cause   原始异常
     */
    public BusinessException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * 返回该异常对应的 HTTP 状态码
     *
     * @return HTTP 状态码
     */
    public abstract int getHttpStatus();
}
