package com.hhxs.novelagent.common.utils;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * 文件工具类
 * <p>提供文件 Hash 计算、格式校验等功能。
 * 白名单配置由 {@link com.hhxs.novelagent.config.TikaProperties} 提供，
 * 业务代码注入配置类后调用本工具类的参数化方法。</p>
 *
 * @author NovelAgent
 */
@Slf4j
public final class FileUtil {

    private FileUtil() {
        // 私有构造函数，防止实例化
    }

    /**
     * 十六进制字符表（用于高性能 Hex 转换）
     */
    private static final char[] HEX_CHARS = "0123456789abcdef".toCharArray();

    /**
     * 计算文件的 SHA-256 Hash
     * <p>注意：此方法不会关闭输入流，调用方负责关闭输入流（使用 try-with-resources）</p>
     *
     * @param inputStream 文件输入流（调用方负责关闭）
     * @return SHA-256 Hash 字符串
     * @throws IOException IO异常
     */
    public static String calculateSha256(InputStream inputStream) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                digest.update(buffer, 0, bytesRead);
            }
            byte[] hashBytes = digest.digest();
            return bytesToHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            log.error("SHA-256 算法不可用", e);
            throw new RuntimeException("SHA-256 算法不可用", e);
        }
    }

    /**
     * 字节数组转十六进制字符串（高性能实现）
     *
     * @param bytes 字节数组
     * @return 十六进制字符串
     */
    private static String bytesToHex(byte[] bytes) {
        char[] hexChars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            hexChars[i * 2] = HEX_CHARS[v >>> 4];
            hexChars[i * 2 + 1] = HEX_CHARS[v & 0x0F];
        }
        return new String(hexChars);
    }

    /**
     * 校验文件扩展名是否在允许的白名单中
     *
     * @param filename         文件名
     * @param allowedExtensions 允许的扩展名列表（从 TikaProperties 注入）
     * @return 是否合法
     */
    public static boolean isValidExtension(String filename, List<String> allowedExtensions) {
        if (filename == null || filename.isEmpty() || allowedExtensions == null || allowedExtensions.isEmpty()) {
            return false;
        }
        String extension = getFileExtension(filename);
        return extension != null && allowedExtensions.contains(extension.toLowerCase());
    }

    /**
     * 校验 MIME 类型是否在允许的白名单中
     *
     * @param mimeType         MIME 类型
     * @param allowedMimeTypes 允许的 MIME 类型列表（从 TikaProperties 注入）
     * @return 是否合法
     */
    public static boolean isValidMimeType(String mimeType, List<String> allowedMimeTypes) {
        if (mimeType == null || mimeType.isEmpty() || allowedMimeTypes == null || allowedMimeTypes.isEmpty()) {
            return false;
        }
        // 去除 charset 后缀（如 "text/plain; charset=UTF-8" → "text/plain"）
        String baseType = mimeType.contains(";") ? mimeType.substring(0, mimeType.indexOf(';')).trim() : mimeType;
        return allowedMimeTypes.contains(baseType.toLowerCase());
    }

    /**
     * 获取文件扩展名
     *
     * @param filename 文件名
     * @return 扩展名（不含点号），如果无法获取返回 null
     */
    public static String getFileExtension(String filename) {
        if (filename == null || filename.isEmpty()) {
            return null;
        }
        int lastDotIndex = filename.lastIndexOf('.');
        if (lastDotIndex < 0 || lastDotIndex == filename.length() - 1) {
            return null;
        }
        return filename.substring(lastDotIndex + 1);
    }

    /**
     * 获取不含扩展名的文件名
     *
     * @param filename 文件名
     * @return 不含扩展名的文件名
     */
    public static String getFileNameWithoutExtension(String filename) {
        if (filename == null || filename.isEmpty()) {
            return filename;
        }
        int lastDotIndex = filename.lastIndexOf('.');
        if (lastDotIndex < 0) {
            return filename;
        }
        return filename.substring(0, lastDotIndex);
    }

    /**
     * 清理文件名，防止路径遍历攻击
     *
     * @param filename 原始文件名
     * @return 清理后的文件名
     */
    public static String sanitizeFilename(String filename) {
        if (filename == null) {
            return null;
        }
        // 移除路径分隔符
        filename = filename.replace("/", "").replace("\\", "");
        // 移除特殊字符，保留中文字符
        filename = filename.replaceAll("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]", "_");
        return filename;
    }

    /**
     * 根据扩展名获取 MIME 类型
     *
     * @param extension 文件扩展名
     * @return MIME 类型，未知扩展名返回 null
     */
    public static String getMimeTypeByExtension(String extension) {
        if (extension == null) {
            return null;
        }
        return switch (extension.toLowerCase()) {
            case "pdf" -> "application/pdf";
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "txt" -> "text/plain";
            case "md" -> "text/markdown";
            default -> null;
        };
    }
}
