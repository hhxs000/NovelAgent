package com.hhxs.novelagent.modules.document.service;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 文本切分服务
 * 实现 Token 分块算法，支持语义边界检测和重叠 Token 机制
 */
@Slf4j
@Service
public class TextChunkService {

    /**
     * 默认块大小（tokens）
     */
    private static final int DEFAULT_CHUNK_SIZE = 512;

    /**
     * 默认重叠大小（tokens）
     */
    private static final int DEFAULT_OVERLAP_SIZE = 50;

    /**
     * 最小块大小（tokens）
     */
    private static final int MIN_CHUNK_SIZE = 100;

    /**
     * 中文句子结束字符
     */
    private static final String CHINESE_SENTENCE_END_CHARS = "。！？；\n";

    /**
     * 英文句子结束字符
     */
    private static final String ENGLISH_SENTENCE_END_CHARS = ".!?;\n";

    /**
     * 所有句子结束字符
     */
    private static final String SENTENCE_END_CHARS = CHINESE_SENTENCE_END_CHARS + ENGLISH_SENTENCE_END_CHARS;

    /**
     * 段落分隔符
     */
    private static final Pattern PARAGRAPH_SEPARATOR = Pattern.compile("\\n\\s*\\n");

    /**
     * Token 估算系数：中文字符
     */
    private static final double CHINESE_TOKEN_FACTOR = 2.5;

    /**
     * Token 估算系数：英文单词
     */
    private static final double ENGLISH_TOKEN_FACTOR = 1.5;

    /**
     * 分隔符的 token 估算
     */
    private static final int SEPARATOR_TOKEN_COUNT = 1;

    /**
     * 将文本切分为多个块
     *
     * @param text 原始文本
     * @return 文本块列表
     */
    public List<TextChunk> chunk(String text) {
        return chunk(text, DEFAULT_CHUNK_SIZE, DEFAULT_OVERLAP_SIZE);
    }

    /**
     * 将文本切分为多个块
     *
     * @param text      原始文本
     * @param chunkSize 块大小（tokens）
     * @return 文本块列表
     */
    public List<TextChunk> chunk(String text, int chunkSize) {
        return chunk(text, chunkSize, DEFAULT_OVERLAP_SIZE);
    }

    /**
     * 将文本切分为多个块
     *
     * @param text        原始文本
     * @param chunkSize   块大小（tokens）
     * @param overlapSize 重叠大小（tokens）
     * @return 文本块列表
     */
    public List<TextChunk> chunk(String text, int chunkSize, int overlapSize) {
        if (text == null || text.isEmpty()) {
            return new ArrayList<>();
        }

        // 参数校验
        if (chunkSize < MIN_CHUNK_SIZE) {
            chunkSize = MIN_CHUNK_SIZE;
        }
        // 重叠大小不能超过块大小的一半
        if (overlapSize < 0 || overlapSize >= chunkSize / 2) {
            overlapSize = Math.min(DEFAULT_OVERLAP_SIZE, chunkSize / 4);
        }

        log.info("开始文本切分: textLength={}, chunkSize={}, overlapSize={}",
                text.length(), chunkSize, overlapSize);

        // 1. 按语义边界分割
        List<String> semanticBlocks = splitBySemanticBoundary(text, chunkSize);

        // 2. 合并小块并添加重叠
        List<TextChunk> chunks = mergeAndOverlap(semanticBlocks, chunkSize, overlapSize);

        log.info("文本切分完成: chunkCount={}", chunks.size());
        return chunks;
    }

    /**
     * 按语义边界分割文本
     * 优先按段落分割，然后按句子分割
     *
     * @param text      原始文本
     * @param chunkSize 块大小
     * @return 语义块列表
     */
    private List<String> splitBySemanticBoundary(String text, int chunkSize) {
        List<String> blocks = new ArrayList<>();

        // 1. 先按段落分割
        String[] paragraphs = PARAGRAPH_SEPARATOR.split(text);

        for (String paragraph : paragraphs) {
            paragraph = paragraph.trim();
            if (paragraph.isEmpty()) {
                continue;
            }

            int paragraphTokenCount = estimateTokenCount(paragraph);

            // 2. 如果段落太长，按句子分割
            if (paragraphTokenCount > chunkSize) {
                List<String> sentences = splitBySentence(paragraph);
                blocks.addAll(sentences);
            } else {
                blocks.add(paragraph);
            }
        }

        return blocks;
    }

    /**
     * 按句子分割文本
     * 支持中文和英文句子边界
     *
     * @param text 文本
     * @return 句子列表
     */
    private List<String> splitBySentence(String text) {
        List<String> sentences = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            current.append(c);

            // 使用 indexOf 进行单字符匹配，比正则更高效
            if (SENTENCE_END_CHARS.indexOf(c) >= 0) {
                String sentence = current.toString().trim();
                if (!sentence.isEmpty()) {
                    sentences.add(sentence);
                }
                current = new StringBuilder();
            }
        }

        // 处理最后一个句子
        String lastSentence = current.toString().trim();
        if (!lastSentence.isEmpty()) {
            sentences.add(lastSentence);
        }

        return sentences;
    }

    /**
     * 合并小块并添加重叠
     *
     * @param blocks      语义块列表
     * @param chunkSize   块大小
     * @param overlapSize 重叠大小
     * @return 文本块列表
     */
    private List<TextChunk> mergeAndOverlap(List<String> blocks, int chunkSize, int overlapSize) {
        List<TextChunk> chunks = new ArrayList<>();
        StringBuilder currentChunk = new StringBuilder();
        int currentTokenCount = 0;
        int chunkIndex = 0;
        int startPos = 0;

        for (int i = 0; i < blocks.size(); i++) {
            String block = blocks.get(i);
            int blockTokenCount = estimateTokenCount(block);

            // 处理超长块：如果单个块超过 chunkSize，需要二次切分
            if (blockTokenCount > chunkSize) {
                // 先保存当前累积的块
                if (currentChunk.length() > 0) {
                    String chunkText = currentChunk.toString().trim();
                    int tokenCount = estimateTokenCount(chunkText);
                    chunks.add(new TextChunk(chunkIndex, chunkText, startPos, startPos + chunkText.length(), tokenCount));
                    chunkIndex++;
                    currentChunk = new StringBuilder();
                    currentTokenCount = 0;
                    startPos += chunkText.length();
                }

                // 对超长块进行二次切分
                List<TextChunk> subChunks = splitLongBlock(block, chunkSize, overlapSize, startPos, chunkIndex);
                chunks.addAll(subChunks);
                chunkIndex += subChunks.size();
                startPos += block.length();
                continue;
            }

            // 计算分隔符的 token 开销
            int separatorTokenCount = currentChunk.length() > 0 ? SEPARATOR_TOKEN_COUNT : 0;

            // 如果当前块加上新块超过大小限制
            if (currentTokenCount + separatorTokenCount + blockTokenCount > chunkSize && currentChunk.length() > 0) {
                // 保存当前块
                String chunkText = currentChunk.toString().trim();
                int tokenCount = estimateTokenCount(chunkText);
                chunks.add(new TextChunk(chunkIndex, chunkText, startPos, startPos + chunkText.length(), tokenCount));
                chunkIndex++;

                // 计算重叠部分
                String overlapText = getOverlapText(chunkText, overlapSize);
                currentChunk = new StringBuilder(overlapText);
                currentTokenCount = estimateTokenCount(overlapText);
                startPos += chunkText.length() - overlapText.length();
                separatorTokenCount = 0; // 重置分隔符计数
            }

            // 添加当前块
            if (currentChunk.length() > 0) {
                currentChunk.append("\n\n");
                currentTokenCount += separatorTokenCount;
            }
            currentChunk.append(block);
            currentTokenCount += blockTokenCount;
        }

        // 处理最后一个块
        if (currentChunk.length() > 0) {
            String chunkText = currentChunk.toString().trim();
            int tokenCount = estimateTokenCount(chunkText);
            chunks.add(new TextChunk(chunkIndex, chunkText, startPos, startPos + chunkText.length(), tokenCount));
        }

        return chunks;
    }

    /**
     * 对超长块进行二次切分
     *
     * @param block       超长块文本
     * @param chunkSize   块大小
     * @param overlapSize 重叠大小
     * @param startPos    在原文中的起始位置
     * @param startIndex  起始块索引
     * @return 切分后的文本块列表
     */
    private List<TextChunk> splitLongBlock(String block, int chunkSize, int overlapSize, int startPos, int startIndex) {
        List<TextChunk> chunks = new ArrayList<>();

        // 按字符逐个累加，找到合适的切分点
        StringBuilder current = new StringBuilder();
        int currentTokenCount = 0;
        int lastCutPos = 0;
        int chunkIndex = startIndex;

        for (int i = 0; i < block.length(); i++) {
            char c = block.charAt(i);
            current.append(c);

            // 简单估算当前字符的 token
            double charToken = Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN ? CHINESE_TOKEN_FACTOR : 0.5;
            currentTokenCount += charToken;

            // 如果达到块大小限制，在句子边界处切分
            if (currentTokenCount >= chunkSize && SENTENCE_END_CHARS.indexOf(c) >= 0) {
                String chunkText = current.toString().trim();
                if (!chunkText.isEmpty()) {
                    chunks.add(new TextChunk(chunkIndex, chunkText, startPos + lastCutPos, startPos + lastCutPos + chunkText.length(), estimateTokenCount(chunkText)));
                    chunkIndex++;
                }

                // 计算重叠
                String overlapText = getOverlapText(chunkText, overlapSize);
                current = new StringBuilder(overlapText);
                currentTokenCount = estimateTokenCount(overlapText);
                lastCutPos = i + 1 - overlapText.length();
            }
        }

        // 处理剩余部分
        if (current.length() > 0) {
            String chunkText = current.toString().trim();
            if (!chunkText.isEmpty()) {
                chunks.add(new TextChunk(chunkIndex, chunkText, startPos + lastCutPos, startPos + lastCutPos + chunkText.length(), estimateTokenCount(chunkText)));
            }
        }

        return chunks;
    }

    /**
     * 获取重叠文本
     * 从文本末尾获取指定 token 数量的文本
     *
     * @param text        文本
     * @param overlapSize 重叠 token 数量
     * @return 重叠文本
     */
    private String getOverlapText(String text, int overlapSize) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        // 从末尾逐字符累加 token 计数
        double tokenCount = 0;
        int charIndex = text.length() - 1;

        while (charIndex >= 0 && tokenCount < overlapSize) {
            char c = text.charAt(charIndex);
            double charToken = Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN ? CHINESE_TOKEN_FACTOR : 0.5;
            tokenCount += charToken;
            charIndex--;
        }

        // 确保在句子边界处截断
        int startPos = charIndex + 1;
        if (startPos > 0) {
            // 向前查找句子边界
            for (int i = startPos; i < text.length(); i++) {
                char c = text.charAt(i);
                if (SENTENCE_END_CHARS.indexOf(c) >= 0) {
                    startPos = i + 1;
                    break;
                }
            }
        }

        return text.substring(startPos);
    }

    /**
     * 估算文本的 token 数量
     * 改进的估算算法：中文字符约 2.5 tokens，英文单词约 1.5 tokens
     *
     * @param text 文本
     * @return 估算的 token 数量
     */
    public static int estimateTokenCount(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }

        double count = 0;
        boolean inWord = false;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);

            // 中文字符
            if (Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN) {
                count += CHINESE_TOKEN_FACTOR;
                inWord = false;
            }
            // 英文字符
            else if (Character.isLetter(c)) {
                if (!inWord) {
                    count += ENGLISH_TOKEN_FACTOR;
                    inWord = true;
                }
            }
            // 数字
            else if (Character.isDigit(c)) {
                if (!inWord) {
                    count += 1.0; // 数字通常 1 token
                    inWord = true;
                }
            }
            // 其他字符（标点、空格等）
            else {
                inWord = false;
            }
        }

        return (int) Math.ceil(count);
    }

    /**
     * 文本块
     */
    @Getter
    public static class TextChunk {
        /**
         * 块序号
         */
        private final int index;

        /**
         * 块文本内容
         */
        private final String text;

        /**
         * 在原文中的起始位置
         */
        private final int startPos;

        /**
         * 在原文中的结束位置
         */
        private final int endPos;

        /**
         * 估算的 token 数量
         */
        private final int tokenCount;

        public TextChunk(int index, String text, int startPos, int endPos, int tokenCount) {
            this.index = index;
            this.text = text;
            this.startPos = startPos;
            this.endPos = endPos;
            this.tokenCount = tokenCount;
        }
    }
}
