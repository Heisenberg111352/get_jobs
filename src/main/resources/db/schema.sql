-- ============================================================================
-- 内存数据库初始化脚本（SQLite 方言）
--
-- 项目使用 SQLite 的「共享缓存内存库」：jdbc:sqlite:file:getjobs-mem?mode=memory&cache=shared
-- 进程退出即消失，不落盘、不依赖任何外部数据库文件。
--
-- 所有语句必须是可重复执行的（CREATE TABLE IF NOT EXISTS / 条件 INSERT），
-- 因为 Spring 每次启动都会重放本脚本。
-- ============================================================================

-- 通用键值配置（BASE_URL / API_KEY / MODEL / HOOK_URL 等）
CREATE TABLE IF NOT EXISTS config (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    config_key   VARCHAR(100) NOT NULL,
    config_value TEXT,
    config_type  VARCHAR(50),
    category     VARCHAR(50),
    description  VARCHAR(255),
    created_at   DATETIME,
    updated_at   DATETIME
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_config_key ON config(config_key);

-- AI 技能介绍与提示词
CREATE TABLE IF NOT EXISTS ai (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    introduce  TEXT,
    prompt     TEXT,
    created_at DATETIME,
    updated_at DATETIME
);

-- 各平台登录 Cookie（内存模式下重启即失效，需重新扫码）
CREATE TABLE IF NOT EXISTS cookie (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    platform     VARCHAR(50) NOT NULL,
    cookie_value TEXT        NOT NULL,
    remark       TEXT,
    created_at   DATETIME,
    updated_at   DATETIME
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_cookie_platform ON cookie(platform);

-- ---------------------------- Boss 直聘 ----------------------------
CREATE TABLE IF NOT EXISTS boss_config (
    id                    INTEGER PRIMARY KEY AUTOINCREMENT,
    debugger              INTEGER,
    wait_time             INTEGER,
    keywords              TEXT,
    city_code             TEXT,
    industry              TEXT,
    job_type              TEXT,
    experience            TEXT,
    degree                TEXT,
    salary                TEXT,
    scale                 TEXT,
    stage                 TEXT,
    say_hi                TEXT,
    expected_salary_min   INTEGER,
    expected_salary_max   INTEGER,
    enable_ai             INTEGER,
    send_img_resume       INTEGER,
    allow_repeat_chat     INTEGER DEFAULT 0,
    repeat_chat_messages  TEXT,
    filter_dead_hr        INTEGER,
    dead_status           TEXT,
    created_at            DATETIME,
    updated_at            DATETIME
);

CREATE TABLE IF NOT EXISTS boss_option (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    type       VARCHAR(50),
    name       VARCHAR(100),
    code       VARCHAR(100),
    sort_order INTEGER,
    created_at DATETIME,
    updated_at DATETIME
);
CREATE INDEX IF NOT EXISTS idx_boss_option_type ON boss_option(type);

-- 一次性数据迁移标记：name 为主键，已执行的迁移不再重复跑（如 boss-blacklist-v2）
CREATE TABLE IF NOT EXISTS app_migration (
    name       TEXT PRIMARY KEY,
    applied_at TEXT
);

CREATE TABLE IF NOT EXISTS boss_industry (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    name       VARCHAR(100),
    code       INTEGER,
    created_at DATETIME,
    updated_at DATETIME
);

CREATE TABLE IF NOT EXISTS boss_blacklist (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    type       VARCHAR(20),
    value      VARCHAR(255),
    created_at DATETIME,
    updated_at DATETIME
);
CREATE INDEX IF NOT EXISTS idx_boss_blacklist_type ON boss_blacklist(type);

CREATE TABLE IF NOT EXISTS boss_data (
    id                INTEGER PRIMARY KEY AUTOINCREMENT,
    encrypt_id        VARCHAR(100),
    encrypt_user_id   VARCHAR(100),
    company_name      VARCHAR(200),
    job_name          VARCHAR(200),
    salary            VARCHAR(100),
    location          VARCHAR(100),
    experience        VARCHAR(100),
    degree            VARCHAR(100),
    hr_name           VARCHAR(100),
    hr_position       VARCHAR(100),
    hr_active_status  VARCHAR(100),
    delivery_status   VARCHAR(20),
    job_description   TEXT,
    job_url           VARCHAR(500),
    recruitment_status VARCHAR(50),
    company_address   TEXT,
    industry          VARCHAR(100),
    introduce         TEXT,
    financing_stage   VARCHAR(50),
    company_scale     VARCHAR(50),
    created_at        DATETIME,
    updated_at        DATETIME
);
CREATE INDEX IF NOT EXISTS idx_boss_data_encrypt_id ON boss_data(encrypt_id);
CREATE INDEX IF NOT EXISTS idx_boss_data_status ON boss_data(delivery_status);
CREATE INDEX IF NOT EXISTS idx_boss_data_company ON boss_data(company_name);

-- 默认页面配置只加载一次的标记表
CREATE TABLE IF NOT EXISTS default_page_config_seed (
    id INTEGER PRIMARY KEY
);

-- ---------------------------- 猎聘 ----------------------------
CREATE TABLE IF NOT EXISTS liepin_config (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    keywords    TEXT,
    city        VARCHAR(100),
    salary_code VARCHAR(100),
    created_at  DATETIME,
    updated_at  DATETIME
);

CREATE TABLE IF NOT EXISTS liepin_data (
    job_id          BIGINT PRIMARY KEY,
    job_title       VARCHAR(200),
    job_link        VARCHAR(300),
    job_salary_text VARCHAR(100),
    job_area        VARCHAR(100),
    job_edu_req     VARCHAR(50),
    job_exp_req     VARCHAR(50),
    job_publish_time VARCHAR(50),
    comp_id         BIGINT,
    comp_name       VARCHAR(200),
    comp_industry   VARCHAR(100),
    comp_scale      VARCHAR(50),
    hr_id           VARCHAR(64),
    hr_name         VARCHAR(50),
    hr_title        VARCHAR(100),
    hr_im_id        VARCHAR(64),
    delivered       INTEGER DEFAULT 0,
    create_time     DATETIME,
    update_time     DATETIME
);

CREATE TABLE IF NOT EXISTS liepin_option (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    type       VARCHAR(50),
    name       VARCHAR(100),
    code       VARCHAR(100),
    sort_order INTEGER,
    created_at DATETIME,
    updated_at DATETIME
);

-- ---------------------------- 51job ----------------------------
CREATE TABLE IF NOT EXISTS job51_config (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    keywords   TEXT,
    job_area   TEXT,
    salary     TEXT,
    created_at DATETIME,
    updated_at DATETIME
);

CREATE TABLE IF NOT EXISTS job51_data (
    job_id           BIGINT PRIMARY KEY,
    job_title        VARCHAR(200),
    job_link         VARCHAR(300),
    job_salary_text  VARCHAR(100),
    job_area         VARCHAR(100),
    job_edu_req      VARCHAR(50),
    job_exp_req      VARCHAR(50),
    job_publish_time VARCHAR(50),
    comp_id          BIGINT,
    comp_name        VARCHAR(200),
    comp_industry    VARCHAR(100),
    comp_scale       VARCHAR(50),
    hr_id            VARCHAR(64),
    hr_name          VARCHAR(50),
    hr_title         VARCHAR(100),
    delivered        INTEGER DEFAULT 0,
    create_time      VARCHAR(50),
    update_time      VARCHAR(50)
);

CREATE TABLE IF NOT EXISTS job51_option (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    type       VARCHAR(50),
    name       VARCHAR(100),
    code       VARCHAR(100),
    sort_order INTEGER,
    created_at DATETIME,
    updated_at DATETIME
);

-- ---------------------------- 智联 ----------------------------
CREATE TABLE IF NOT EXISTS zhilian_config (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    keywords   TEXT,
    city_code  VARCHAR(100),
    salary     VARCHAR(100),
    created_at DATETIME,
    updated_at DATETIME
);

CREATE TABLE IF NOT EXISTS zhilian_data (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    job_id          VARCHAR(64),
    job_title       VARCHAR(200),
    job_link        VARCHAR(300),
    salary          VARCHAR(100),
    location        VARCHAR(100),
    experience      VARCHAR(100),
    degree          VARCHAR(100),
    company_name    VARCHAR(200),
    delivery_status VARCHAR(20) DEFAULT '未投递',
    create_time     DATETIME,
    update_time     DATETIME
);

CREATE TABLE IF NOT EXISTS zhilian_option (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    type       VARCHAR(50),
    name       VARCHAR(100),
    code       VARCHAR(100),
    sort_order INTEGER,
    created_at DATETIME,
    updated_at DATETIME
);

-- ============================================================================
-- 启动种子数据
--
-- 说明：内存库没有随包发布的字典表，BossOptionService 会把名称映射为 code。
-- 字典缺失时 toCodes() 会退化为不限（"0"），搜索条件不生效但不会报错。
-- 这里预置「上海」是因为仓库默认配置（defaults/page-config.json）用的就是上海，
-- 编码 101020100 与本仓库 PlaywrightController 的示例 URL 一致。
-- 需要更多城市时，在下方追加同样的条件 INSERT 即可。
-- ============================================================================
INSERT INTO boss_option (type, name, code, sort_order, created_at, updated_at)
SELECT 'city', '上海', '101020100', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM boss_option WHERE type = 'city' AND code = '101020100');
