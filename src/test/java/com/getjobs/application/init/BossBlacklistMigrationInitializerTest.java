package com.getjobs.application.init;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.sqlite.SQLiteDataSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class BossBlacklistMigrationInitializerTest {
    @TempDir Path directory;
    private JdbcTemplate jdbc;
    private BossBlacklistMigrationInitializer initializer;

    @BeforeEach
    void setup() {
        SQLiteDataSource source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + directory.resolve("test.db"));
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE boss_blacklist (id INTEGER PRIMARY KEY AUTOINCREMENT, type VARCHAR(20), value VARCHAR(255))");
        initializer = new BossBlacklistMigrationInitializer(jdbc);
    }

    @Test
    void normalizesExistingBlacklistOnceAndKeepsRecruiter() {
        jdbc.update("INSERT INTO boss_blacklist (type, value) VALUES ('company', '三七互娱')");
        jdbc.update("INSERT INTO boss_blacklist (type, value) VALUES ('company', '法本')");
        jdbc.update("INSERT INTO boss_blacklist (type, value) VALUES ('job', '视觉')");
        jdbc.update("INSERT INTO boss_blacklist (type, value) VALUES ('job', '外包')");
        jdbc.update("INSERT INTO boss_blacklist (type, value) VALUES ('recruiter', '猎头')");

        initializer.run();

        assertEquals(11, count("type = 'company'"));
        assertEquals(2, count("type = 'job'"));
        assertEquals(1, count("type = 'recruiter'"));
        assertEquals(0, count("value IN ('三七互娱', '法本', '视觉', '外包')"));
        assertEquals(1, count("type = 'job' AND value = '驻场'"));
        assertEquals(1, count("type = 'job' AND value = '短期'"));
        assertEquals(1, count("type = 'company' AND value = '法本信息'"));
        assertEquals(1, count("type = 'recruiter' AND value = '猎头'"));

        // 一次性：用户后续新增的公司不会被下次重启覆盖
        jdbc.update("INSERT INTO boss_blacklist (type, value) VALUES ('company', '用户自加公司')");
        initializer.run();
        assertEquals(12, count("type = 'company'"));
        assertEquals(1, count("value = '用户自加公司'"));
    }

    @Test
    void emptyDatabaseGetsTargetListOnly() {
        initializer.run();
        // 迁移只写 company(11) + job(2)；recruiter 不归它管
        assertEquals(13, count("1 = 1"));
        assertEquals(11, count("type = 'company'"));
        assertEquals(2, count("type = 'job'"));
    }

    private int count(String where) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM boss_blacklist WHERE " + where, Integer.class);
        return n == null ? 0 : n;
    }
}
