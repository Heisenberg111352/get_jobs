-- 全国前十 IT 外包公司黑名单（Boss 直聘）
--
-- 用途：屏蔽外包/人力外包公司的投递，避免无效沟通。
-- 匹配规则：Boss.java 中是 `公司名.contains(黑名单词)`，
--           所以这里存的是公司简称，只要 Boss 返回的公司名包含该词即命中。
-- 用法（在项目根目录执行，二选一）：
--   sqlite3 data/db/getjobs.db < docs/boss-blacklist-outsourcing.sql
--   或：python -c "import sqlite3,pathlib; c=sqlite3.connect('data/db/getjobs.db'); c.executescript(pathlib.Path('docs/boss-blacklist-outsourcing.sql').read_text(encoding='utf-8')); c.commit()"
--
-- 特性：幂等（WHERE NOT EXISTS），可重复执行，不会产生重复记录。
-- 说明：只插入 type='company' 的记录，不影响职位/招聘者黑名单。

-- 中软国际（用户指定）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '中软国际'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '中软国际');

-- 软通动力（IT 外包）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '软通动力'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '软通动力');

-- 中电金信（原文思海辉）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '中电金信'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '中电金信');

-- 博彦科技（IT 外包）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '博彦科技'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '博彦科技');

-- 东软集团（IT 外包）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '东软集团'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '东软集团');

-- 中科软（IT 外包）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '中科软'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '中科软');

-- 科锐国际（人力外包）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '科锐国际'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '科锐国际');

-- 润和软件（IT 外包）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '润和软件'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '润和软件');

-- 神州信息（IT 外包）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '神州信息'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '神州信息');

-- 神州数码（神州信息全称「神州数码信息服务股份有限公司」，单靠「神州信息」匹配不上）
INSERT INTO boss_blacklist (type, value)
SELECT 'company', '神州数码'
WHERE NOT EXISTS (SELECT 1 FROM boss_blacklist WHERE type = 'company' AND value = '神州数码');
