package com.hhxs.novelagent.modules.document.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * RustFS 对象存储服务
 * 封装 S3 API，提供文件上传、下载、删除功能
 *
 * 注意：调用方在使用 downloadAsStream 方法后必须关闭返回的 InputStream
 */
@Slf4j
@Service
public class RustFsStorageService {

    @Value("${storage.endpoint:http://localhost:9000}")
    private String endpoint;

    @Value("${storage.access-key:rustfsadmin}")
    private String accessKey;

    @Value("${storage.secret-key:rustfsadmin}")
    private String secretKey;

    @Value("${storage.bucket:novel-agent}")
    private String bucket;

    @Value("${storage.region:us-east-1}")
    private String region;

    /**
     * S3 客户端
     */
    private S3Client s3Client;

    /**
     * 初始化 S3 客户端
     */
    @PostConstruct
    public void init() {
        log.info("初始化 RustFS 客户端: endpoint={}, bucket={}", endpoint, bucket);

        AwsBasicCredentials credentials = AwsBasicCredentials.create(accessKey, secretKey);

        s3Client = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .credentialsProvider(StaticCredentialsProvider.create(credentials))
                .region(Region.of(region))
                .forcePathStyle(true) // RustFS 需要 path-style
                .overrideConfiguration(b -> b
                        .apiCallTimeout(Duration.ofSeconds(30))
                        .apiCallAttemptTimeout(Duration.ofSeconds(10)))
                .build();

        // 确保 bucket 存在
        ensureBucketExists();
    }

    /**
     * 确保 bucket 存在
     *
     * @throws RuntimeException 如果初始化失败
     */
    private void ensureBucketExists() {
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            log.info("Bucket 已存在: {}", bucket);
        } catch (NoSuchBucketException e) {
            log.info("创建 Bucket: {}", bucket);
            try {
                s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
                log.info("Bucket 创建成功: {}", bucket);
            } catch (Exception createEx) {
                log.error("创建 Bucket 失败: {}", bucket, createEx);
                throw new RuntimeException("初始化 RustFS 失败：无法创建 Bucket " + bucket, createEx);
            }
        } catch (Exception e) {
            log.error("检查 Bucket 失败，RustFS 服务可能不可用: endpoint={}, bucket={}", endpoint, bucket, e);
            throw new RuntimeException("初始化 RustFS 失败：无法连接到 " + endpoint, e);
        }
    }

    /**
     * 上传文件
     *
     * @param key          文件键
     * @param content      文件内容
     * @param contentType  内容类型
     * @return 文件访问路径
     * @throws IOException IO异常
     */
    public String upload(String key, String content, String contentType) throws IOException {
        return upload(key, content.getBytes(StandardCharsets.UTF_8), contentType);
    }

    /**
     * 上传文件
     *
     * @param key          文件键
     * @param content      文件内容（字节数组）
     * @param contentType  内容类型
     * @return 文件访问路径
     * @throws IOException IO异常
     */
    public String upload(String key, byte[] content, String contentType) throws IOException {
        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .contentType(contentType)
                    .build();

            s3Client.putObject(request, RequestBody.fromBytes(content));

            String path = bucket + "/" + key;
            log.info("文件上传成功: path={}", path);
            return path;
        } catch (Exception e) {
            log.error("文件上传失败: key={}", key, e);
            throw new IOException("文件上传失败: " + e.getMessage(), e);
        }
    }

    /**
     * 上传文件（从输入流）
     * 注意：此方法不会关闭传入的 InputStream，调用方负责关闭
     *
     * @param key           文件键
     * @param inputStream   输入流（调用方负责关闭）
     * @param contentLength 内容长度
     * @param contentType   内容类型
     * @return 文件访问路径
     * @throws IOException IO异常
     */
    public String upload(String key, InputStream inputStream, long contentLength, String contentType) throws IOException {
        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .contentType(contentType)
                    .build();

            s3Client.putObject(request, RequestBody.fromInputStream(inputStream, contentLength));

            String path = bucket + "/" + key;
            log.info("文件上传成功: path={}", path);
            return path;
        } catch (Exception e) {
            log.error("文件上传失败: key={}", key, e);
            throw new IOException("文件上传失败: " + e.getMessage(), e);
        }
    }

    /**
     * 下载文件为字符串
     *
     * @param key 文件键
     * @return 文件内容
     * @throws IOException IO异常
     */
    public String downloadAsString(String key) throws IOException {
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .build();

            // 使用 try-with-resources 确保 InputStream 被关闭
            try (InputStream inputStream = s3Client.getObject(request)) {
                String content = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
                log.info("文件下载成功: key={}, length={}", key, content.length());
                return content;
            }
        } catch (Exception e) {
            log.error("文件下载失败: key={}", key, e);
            throw new IOException("文件下载失败: " + e.getMessage(), e);
        }
    }

    /**
     * 下载文件（返回输入流）
     * 注意：调用方必须关闭返回的 InputStream
     *
     * @param key 文件键
     * @return 输入流（调用方必须关闭）
     * @throws IOException IO异常
     */
    public InputStream downloadAsStream(String key) throws IOException {
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .build();

            return s3Client.getObject(request);
        } catch (Exception e) {
            log.error("文件下载失败: key={}", key, e);
            throw new IOException("文件下载失败: " + e.getMessage(), e);
        }
    }

    /**
     * 删除文件
     *
     * @param key 文件键
     * @throws IOException IO异常
     */
    public void delete(String key) throws IOException {
        try {
            DeleteObjectRequest request = DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .build();

            s3Client.deleteObject(request);
            log.info("文件删除成功: key={}", key);
        } catch (Exception e) {
            log.error("文件删除失败: key={}", key, e);
            throw new IOException("文件删除失败: " + e.getMessage(), e);
        }
    }

    /**
     * 检查文件是否存在
     *
     * @param key 文件键
     * @return 是否存在
     */
    public boolean exists(String key) {
        try {
            HeadObjectRequest request = HeadObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .build();

            s3Client.headObject(request);
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (Exception e) {
            log.error("检查文件存在失败: key={}", key, e);
            return false;
        }
    }

    /**
     * 获取文件大小
     *
     * @param key 文件键
     * @return 文件大小（字节）
     * @throws IOException IO异常
     */
    public long getSize(String key) throws IOException {
        try {
            HeadObjectRequest request = HeadObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .build();

            HeadObjectResponse response = s3Client.headObject(request);
            return response.contentLength();
        } catch (Exception e) {
            log.error("获取文件大小失败: key={}", key, e);
            throw new IOException("获取文件大小失败: " + e.getMessage(), e);
        }
    }

    /**
     * 构建小说设定存储键（已废弃，保留兼容）
     *
     * @param novelId     小说ID
     * @param contentHash 内容 Hash
     * @return 存储键
     * @deprecated 使用 {@link #buildGeneralDocKey(Long, String)} 替代
     */
    @Deprecated
    public static String buildKey(Long novelId, String contentHash) {
        return "novel-settings/" + novelId + "/" + contentHash + ".txt";
    }

    /**
     * 构建通用设定文档存储键
     * <p>用于设定文件，路径格式：general-docs/{userId}/{contentHash}.txt</p>
     *
     * @param userId      用户ID
     * @param contentHash 内容 Hash
     * @return 存储键
     */
    public static String buildGeneralDocKey(Long userId, String contentHash) {
        return "general-docs/" + userId + "/" + contentHash + ".txt";
    }

    /**
     * 构建章节文档存储键
     * <p>用于章节文件，路径格式：chapters/{novelId}/{contentHash}.txt</p>
     *
     * @param novelId     小说ID
     * @param contentHash 内容 Hash
     * @return 存储键
     */
    public static String buildChapterDocKey(Long novelId, String contentHash) {
        return "chapters/" + novelId + "/" + contentHash + ".txt";
    }

    /**
     * 销毁时关闭客户端
     */
    @PreDestroy
    public void destroy() {
        if (s3Client != null) {
            s3Client.close();
            log.info("RustFS 客户端已关闭");
        }
    }
}
