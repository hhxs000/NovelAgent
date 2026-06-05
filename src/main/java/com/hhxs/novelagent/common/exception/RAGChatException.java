package com.hhxs.novelagent.common.exception;

/**
 * RAG 对话异常抽象基类
 * <p>继承 {@link BusinessException}，作为 RAG 对话模块所有业务异常的根。
 * 子类需实现 {@link #getHttpStatus()}。</p>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
public abstract class RAGChatException extends BusinessException {

    public RAGChatException(String message) {
        super(message);
    }

    public RAGChatException(String message, Throwable cause) {
        super(message, cause);
    }
}
