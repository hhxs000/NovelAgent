package com.hhxs.novelagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Tika 文档解析配置属性
 * <p>
 * 从 application.yml 中读取 app.tika 前缀的配置信息，
 * 包括允许的文件类型白名单和文件大小限制。
 * 业务代码直接注入此配置类使用即可。
 * </p>
 *
 * @author NovelAgent
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.tika")
public class TikaProperties {

    /**
     * 允许的文件 MIME 类型白名单
     * <p>从 application.yml 的 app.tika.allow-file-types 读取</p>
     */
    private List<String> allowFileTypes;

    /**
     * 允许的文件扩展名白名单
     * <p>从 application.yml 的 app.tika.allow-extensions 读取</p>
     */
    private List<String> allowExtensions;

    /**
     * 单文件最大大小（字节），默认 5MB
     * <p>从 application.yml 的 app.tika.max-file-size 读取</p>
     */
    private long maxFileSize = 5 * 1024 * 1024;
}
