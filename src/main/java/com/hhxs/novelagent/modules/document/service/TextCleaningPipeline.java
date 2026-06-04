package com.hhxs.novelagent.modules.document.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * 文本清洗管道
 * <p>
 * 对文档解析后的原始文本进行多步清洗，去除噪声内容，
 * 为后续向量化和检索提供高质量的纯文本。
 * </p>
 *
 * <p>清洗步骤（按顺序执行）：</p>
 * <ol>
 *   <li>空白行压缩 — 将连续多个空行压缩为单个空行</li>
 *   <li>行内空白规范化 — 将连续的制表符/空格替换为单个空格</li>
 *   <li>控制字符清理 — 移除不可见控制字符（保留换行符）</li>
 *   <li>全角/半角规范化 — 将全角字母数字符号转换为半角</li>
 *   <li>特殊字符清理 — 零宽字符、BOM、不可打印字符等</li>
 *   <li>首尾空白裁剪 — 去除文本首尾的空白字符</li>
 * </ol>
 *
 * @author NovelAgent
 */
@Slf4j
@Component
public class TextCleaningPipeline {

    /**
     * 最大文本长度（10MB），超过此长度将截断
     */
    private static final int MAX_TEXT_LENGTH = 10 * 1024 * 1024;

    // ==================== 正则模式（编译一次，重复使用） ====================

    /**
     * 匹配 2 个以上连续换行符（保留段落分隔）
     */
    private static final Pattern MULTIPLE_NEWLINES = Pattern.compile("\\n{3,}");

    /**
     * 匹配连续的空白字符（空格、制表符等，不含换行）
     */
    private static final Pattern MULTIPLE_SPACES = Pattern.compile("[ \\t]+");

    /**
     * 匹配控制字符（\\x00-\\x08, \\x0B-\\x0C, \\x0E-\\x1F）
     * 保留换行符 \\n (\\x0A) 和回车符 \\r (\\x0D)
     */
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]");

    /**
     * 匹配零宽字符：零宽空格(U+200B)、零宽不连字(U+200C)、零宽连字(U+200D)、
     * 零宽不换行空格(U+FEFF/BOM)、左右标记(U+200E/U+200F)、
     * 行分隔符(U+2028)、段分隔符(U+2029)
     */
    private static final Pattern ZERO_WIDTH_CHARS = Pattern.compile("[\\u200B-\\u200F\\uFEFF\\u2028\\u2029]");

    /**
     * 匹配不间断空格(U+00A0)和窄不间断空格(U+202F)，替换为普通空格而非删除
     */
    private static final Pattern NON_BREAKING_SPACE = Pattern.compile("[\\u00A0\\u202F]");

    /**
     * 匹配不可打印字符：软连字符(U+00AD)、对象替换符(U+FFFC)、
     * 未定义字符(U+FFFD)、字连接符(U+2060)、
     * 双向文本控制字符(U+2066-U+2069)、行内注释锚点(U+FFF9-U+FFFB)
     */
    private static final Pattern NON_PRINTABLE = Pattern.compile(
            "[\\u00AD\\uFFFC\\uFFFD\\u2060\\u2066-\\u2069\\uFFF9-\\uFFFB]");

    /**
     * 匹配各类不可见的 Unicode 格式控制字符（全量过滤）
     * <p>包括：</p>
     * <ul>
     *   <li>U+0600-U+0604 — 阿拉伯文格式控制字符</li>
     *   <li>U+061C — 阿拉伯字母标记</li>
     *   <li>U+070F — 叙利亚文缩写标记</li>
     *   <li>U+200E-U+200F — 左右方向标记（也在 ZERO_WIDTH_CHARS 范围内，重复确保）</li>
     *   <li>U+202A-U+202E — 双向文本控制字符</li>
     * </ul>
     */
    private static final Pattern UNICODE_CONTROLS = Pattern.compile(
            "[\\u0600-\\u0604\\u061C\\u070F\\u202A-\\u202E]");

    /**
     * 匹配行首/行尾的空白字符
     */
    private static final Pattern LINE_TRIM = Pattern.compile("^[ \\t]+|[ \\t]+$", Pattern.MULTILINE);

    // ==================== 清洗步骤（可插拔的函数链） ====================

    /**
     * 清洗步骤列表，按顺序执行
     */
    private final List<UnaryOperator<String>> steps;

    public TextCleaningPipeline() {
        this.steps = new ArrayList<>();
        // 按设计文档顺序注册清洗步骤
        this.steps.add(this::compressBlankLines);
        this.steps.add(this::normalizeWhitespace);
        this.steps.add(this::removeControlChars);
        this.steps.add(this::normalizeFullWidth);
        this.steps.add(this::removeSpecialChars);
        this.steps.add(this::trimEdges);
        this.steps.add(this::truncateIfNeeded);
    }

    // ==================== 公共 API ====================

    /**
     * 对原始文本执行完整的清洗管道
     *
     * @param rawText 原始文档文本
     * @return 清洗后的文本，如果输入为 null 则返回空字符串
     */
    public String clean(String rawText) {
        if (rawText == null || rawText.isEmpty()) {
            return "";
        }

        String result = rawText;
        for (UnaryOperator<String> step : steps) {
            try {
                String before = result;
                result = step.apply(result);
                // 仅在内容发生变化时记录日志，避免日志刷屏
                if (!before.equals(result)) {
                    log.debug("清洗步骤执行: length {} -> {}", before.length(), result.length());
                }
            } catch (Exception e) {
                // 单个步骤失败不应影响整体流程，记录日志后继续
                log.warn("清洗步骤执行异常，跳过此步骤: {}", e.getMessage());
            }
        }

        log.debug("文本清洗完成: 原始长度={}, 清洗后长度={}", rawText.length(), result.length());
        return result;
    }

    // ==================== 各清洗步骤实现 ====================

    /**
     * [步骤1] 空白行压缩
     * <p>将连续 3 个及以上的换行符压缩为 2 个换行符（保留一个空行作为段落分隔）</p>
     *
     * @param text 原始文本
     * @return 压缩空白行后的文本
     */
    public String compressBlankLines(String text) {
        return MULTIPLE_NEWLINES.matcher(text).replaceAll("\n\n");
    }

    /**
     * [步骤2] 行内空白规范化
     * <p>将行内连续的制表符/空格替换为单个空格，避免 Token 切分时产生大量空白 Token</p>
     *
     * @param text 原始文本
     * @return 空白规范化后的文本
     */
    public String normalizeWhitespace(String text) {
        return MULTIPLE_SPACES.matcher(text).replaceAll(" ");
    }

    /**
     * [步骤3] 控制字符清理
     * <p>移除 ASCII 控制字符（0x00-0x1F），但保留换行符(\\n, 0x0A)和回车符(\\r, 0x0D）</p>
     * <p>这些控制字符通常来自 PDF 或旧版 Word 文档的格式标记</p>
     *
     * @param text 原始文本
     * @return 清理控制字符后的文本
     */
    public String removeControlChars(String text) {
        return CONTROL_CHARS.matcher(text).replaceAll("");
    }

    /**
     * [步骤4] 全角/半角规范化
     * <p>将全角字母、数字、符号转换为对应的半角字符，统一文本格式</p>
     * <p>全角字符范围：FF01-FF5E 对应半角 21-7E，全角空格 3000 对应半角空格 0020</p>
     *
     * @param text 原始文本
     * @return 规范化后的文本
     */
    public String normalizeFullWidth(String text) {
        char[] chars = text.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            char c = chars[i];
            // 全角空格 (U+3000) → 半角空格 (U+0020)
            if (c == '　') {
                chars[i] = ' ';
            }
            // 全角字母数字符号 (U+FF01 ~ U+FF5E) → 半角 (U+0021 ~ U+007E)
            else if (c >= '！' && c <= '～') {
                chars[i] = (char) (c - 0xFF01 + 0x0021);
            }
            // 全角数字 0-9 (U+FF10 ~ U+FF19) 已在上面范围中，但这里做更精确的映射
            // 全角大写字母 A-Z (U+FF21 ~ U+FF3A) → 半角 (U+0041 ~ U+005A)
            // 全角小写字母 a-z (U+FF41 ~ U+FF5A) → 半角 (U+0061 ~ U+007A)
        }
        return new String(chars);
    }

    /**
     * [步骤5] 特殊字符清理（全量过滤）
     * <p>移除零宽字符、BOM、不间断空格、行分隔符、段分隔符、
     * Unicode 格式控制字符等所有不可见的干扰字符</p>
     * <p>这些字符肉眼不可见但会干扰文本处理和 Token 化</p>
     *
     * @param text 原始文本
     * @return 清理特殊字符后的文本
     */
    public String removeSpecialChars(String text) {
        // 1. 零宽字符和 Unicode 控制字符（包括 BOM U+FEFF）
        String result = ZERO_WIDTH_CHARS.matcher(text).replaceAll("");
        // 2. Unicode 格式控制字符（阿拉伯文、叙利亚文、双向文本控制）
        result = UNICODE_CONTROLS.matcher(result).replaceAll("");
        // 3. 不间断空格和窄不间断空格 → 替换为普通空格（保留词间分隔）
        result = NON_BREAKING_SPACE.matcher(result).replaceAll(" ");
        // 4. 其他不可打印字符（软连字符、对象替换符、字连接符等）
        result = NON_PRINTABLE.matcher(result).replaceAll("");
        return result;
    }

    /**
     * [步骤6] 首尾空白裁剪
     * <p>去除全文首尾的空白字符，同时去除每行首尾的空白字符</p>
     *
     * @param text 原始文本
     * @return 裁剪后的文本
     */
    public String trimEdges(String text) {
        // 先去除每行首尾空白
        String result = LINE_TRIM.matcher(text).replaceAll("");
        // 再去除全文首尾空白
        return result.trim();
    }

    /**
     * [步骤7] 长度截断（安全阀）
     * <p>当文本超过最大长度限制时进行截断，防止 OOM</p>
     *
     * @param text 清洗后的文本
     * @return 截断后的文本
     */
    String truncateIfNeeded(String text) {
        if (text.length() > MAX_TEXT_LENGTH) {
            log.warn("文本超过最大长度限制，进行截断: {} > {}", text.length(), MAX_TEXT_LENGTH);
            return text.substring(0, MAX_TEXT_LENGTH);
        }
        return text;
    }
}
