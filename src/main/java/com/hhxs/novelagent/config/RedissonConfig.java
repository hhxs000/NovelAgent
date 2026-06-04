package com.hhxs.novelagent.config;

import lombok.extern.slf4j.Slf4j;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson 客户端配置
 * <p>由于项目使用 standalone 版本（非 redisson-spring-boot-starter），
 * 需手动读取 YML 配置并创建 RedissonClient Bean。</p>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
@Slf4j
@Configuration
public class RedissonConfig {

    @Value("${redisson.single-server-config.address}")
    private String address;

    @Value("${redisson.single-server-config.password:}")
    private String password;

    @Value("${redisson.single-server-config.database:0}")
    private int database;

    /**
     * 创建 RedissonClient Bean
     * <p>使用程序化配置，从 YML 读取连接参数。destroyMethod 为 shutdown，
     * 确保应用关闭时释放 Netty 资源。</p>
     */
    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient() {
        Config config = new Config();
        String resolvedPassword = (password != null && !password.isEmpty()) ? password : null;
        config.useSingleServer()
                .setAddress(address)
                .setPassword(resolvedPassword)
                .setDatabase(database)
                .setConnectionPoolSize(16)
                .setConnectionMinimumIdleSize(2);
        log.info("Redisson 客户端初始化完成: address={}, database={}", address, database);
        return Redisson.create(config);
    }
}
