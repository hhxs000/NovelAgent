package com.hhxs.novelagent.common.exception;

/**
 * 向量检索失败异常
 * <p>当两阶段向量检索（严格召回 → 扩召回）均未找到有效知识库片段时抛出。
 * 抛出此异常意味着当前问题在知识库中无可匹配内容。</p>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
public class RetrievalFailedException extends RAGChatException {

    public RetrievalFailedException(String query) {
        super("未在知识库中找到与您问题相关的内容，请尝试换个问法: " + truncated(query));
    }

    public RetrievalFailedException(String query, int firstRoundTopK, int secondRoundTopK) {
        super(String.format(
                "未在知识库中找到相关内容（首轮召回%d条、扩召回%d条后仍无匹配），请尝试换个问法: %s",
                firstRoundTopK, secondRoundTopK, truncated(query)));
    }

    @Override
    public int getHttpStatus() {
        return 422;
    }

    /** 截断过长查询，避免日志/异常信息过长 */
    private static String truncated(String s) {
        return s == null ? "null" : (s.length() > 50 ? s.substring(0, 50) + "..." : s);
    }
}
