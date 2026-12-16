-- Boss 黑名单归一（手动版；正常不需要执行，代码里已内置一次性自动迁移）
--
-- 目标状态：
--   公司黑名单 = 十家 IT 外包公司（11 个词：「神州数码」为「神州信息」全称的匹配别名）
--   岗位黑名单 = 驻场、短期
--   招聘者黑名单保持不动（如「猎头」）
--
-- 自动生效：拉取代码后重启应用，BossBlacklistMigrationInitializer 会用 app_migration
--           标记执行一次，把已有库归一为目标名单；之后页面上的增删不会被覆盖。
-- 手动执行（可选，要求服务已停或不在意并发写）：
--   sqlite3 data/db/getjobs.db < docs/boss-blacklist-reset.sql
--
-- 说明：先清空 company/job 两类再写入目标名单，重复执行结果一致。

DELETE FROM boss_blacklist WHERE type IN ('company', 'job');

INSERT INTO boss_blacklist (type, value) VALUES ('company', '中软国际');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '软通动力');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '东软集团');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '中电金信');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '博彦科技');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '法本信息');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '中科软');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '润和软件');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '神州信息');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '神州数码');
INSERT INTO boss_blacklist (type, value) VALUES ('company', '科锐国际');

INSERT INTO boss_blacklist (type, value) VALUES ('job', '驻场');
INSERT INTO boss_blacklist (type, value) VALUES ('job', '短期');
