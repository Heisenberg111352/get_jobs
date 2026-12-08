package com.getjobs.application.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 在 Spring 创建 DataSource 之前，把文件型 SQLite 的父目录建好。
 *
 * <p>SQLite JDBC 会自己创建 .db 文件，但<b>不会</b>创建它所在的目录：如果
 * {@code ./data/db} 不存在，首次启动就会抛 {@code path to '...' does not exist}。
 * 而 DataSource 是由自动配置在容器刷新期实例化的，普通 {@code ApplicationRunner}
 * 跑得太晚，所以这里用 {@link EnvironmentPostProcessor} 在环境准备阶段先补目录。
 *
 * <p>内存库 URL（{@code mode=memory}）和纯 {@code :memory:} 会被跳过，不做任何 IO。
 */
public class SqliteStorageEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final String JDBC_SQLITE_PREFIX = "jdbc:sqlite:";
    private static final String FILE_PREFIX = "file:";

    @Override
    public void postProcessEnvironment(org.springframework.core.env.ConfigurableEnvironment environment,
                                       SpringApplication application) {
        Path dir = resolveParentDirectory(environment.getProperty("spring.datasource.url"));
        if (dir == null) {
            return;
        }
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建 SQLite 数据目录：" + dir.toAbsolutePath(), e);
        }
    }

    /**
     * 从 JDBC URL 推导出需要创建的父目录；内存库或非 SQLite URL 返回 {@code null}。
     */
    static Path resolveParentDirectory(String url) {
        if (url == null || !url.startsWith(JDBC_SQLITE_PREFIX)) {
            return null;
        }
        if (url.contains("mode=memory")) {
            return null;
        }
        String path = url.substring(JDBC_SQLITE_PREFIX.length());
        if (path.startsWith(FILE_PREFIX)) {
            path = path.substring(FILE_PREFIX.length());
        }
        int queryIndex = path.indexOf('?');
        if (queryIndex >= 0) {
            path = path.substring(0, queryIndex);
        }
        path = path.trim();
        if (path.isEmpty() || ":memory:".equals(path)) {
            return null;
        }
        // 允许 jdbc:sqlite:C:/xx/a.db 这类未带 file: 前缀的写法
        Path dbFile = Path.of(path).toAbsolutePath();
        return dbFile.getParent();
    }

    @Override
    public int getOrder() {
        // 必须晚于 ConfigDataEnvironmentPostProcessor（它也是 HIGHEST_PRECEDENCE + 10），
        // 否则此时 application.yaml 还没解析，读不到 spring.datasource.url。
        // 同时仍早于容器刷新（DataSource 自动配置在刷新期才实例化）。
        return Ordered.LOWEST_PRECEDENCE;
    }
}
