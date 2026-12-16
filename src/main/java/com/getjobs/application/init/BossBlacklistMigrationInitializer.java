package com.getjobs.application.init;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 一次性把 Boss 黑名单归一为目标名单，让已有数据库拉取代码后重启即可生效：
 * <ul>
 *   <li>公司黑名单：只保留十家 IT 外包公司（另附「神州数码」作为神州信息全称的匹配别名）</li>
 *   <li>岗位黑名单：只保留「驻场」「短期」</li>
 *   <li>招聘者黑名单（如「猎头」）保持不动</li>
 * </ul>
 *
 * <p>通过 {@code app_migration} 表记录是否已执行：只跑一次，之后用户在页面上
 * 增删黑名单不会被重启覆盖。新鲜空库由 {@link DefaultPageConfigInitializer} 先写入
 * 同样的默认名单（{@code defaults/page-config.json}），本迁移随后执行结果一致。
 *
 * <p>顺序必须晚于 {@link DefaultPageConfigInitializer}（{@code HIGHEST_PRECEDENCE}），
 * 否则空库场景下默认名单会在迁移之后又被写回旧内容。
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class BossBlacklistMigrationInitializer implements CommandLineRunner {
    static final String MIGRATION_NAME = "boss-blacklist-v2";

    /** 外包十家（「神州数码」为「神州信息」全称「神州数码信息服务」的匹配别名，共 10 家 / 11 词） */
    static final List<String> COMPANY_BLACKLIST = List.of(
            "中软国际", "软通动力", "东软集团", "中电金信", "博彦科技",
            "法本信息", "中科软", "润和软件", "神州信息", "神州数码", "科锐国际");

    static final List<String> JOB_BLACKLIST = List.of("驻场", "短期");

    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public void run(String... args) {
        jdbc.execute("CREATE TABLE IF NOT EXISTS app_migration (name TEXT PRIMARY KEY, applied_at TEXT)");
        Integer applied = jdbc.queryForObject(
                "SELECT COUNT(*) FROM app_migration WHERE name = ?", Integer.class, MIGRATION_NAME);
        if (applied != null && applied > 0) {
            return;
        }

        jdbc.update("DELETE FROM boss_blacklist WHERE type IN ('company', 'job')");
        for (String value : COMPANY_BLACKLIST) {
            jdbc.update("INSERT INTO boss_blacklist (type, value) VALUES ('company', ?)", value);
        }
        for (String value : JOB_BLACKLIST) {
            jdbc.update("INSERT INTO boss_blacklist (type, value) VALUES ('job', ?)", value);
        }
        jdbc.update("INSERT INTO app_migration (name, applied_at) VALUES (?, datetime('now'))", MIGRATION_NAME);
        log.info("Boss 黑名单已归一：公司 {} 词、岗位 {} 词（招聘者黑名单保持不变）",
                COMPANY_BLACKLIST.size(), JOB_BLACKLIST.size());
    }
}
