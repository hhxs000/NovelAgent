package com.hhxs.novelagent.common.exception;

/**
 * 会话不存在异常
 * <p>当查询或操作的会话不属于当前用户，或会话已被删除时抛出。</p>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
public class SessionNotFoundException extends RAGChatException {

    public SessionNotFoundException(Long sessionId) {
        super("会话不存在或已被删除: sessionId=" + sessionId);
    }

    public SessionNotFoundException(Long sessionId, Long userId) {
        super("会话不存在或无权访问: sessionId=" + sessionId + ", userId=" + userId);
    }

    @Override
    public int getHttpStatus() {
        return 404;
    }
}
