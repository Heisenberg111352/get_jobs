-- 个人投递配置（Boss 直聘）
--
-- 用途：把本机调好的投递偏好带到其他机器 / 新环境，免去手工重配。
-- 用法（在项目根目录执行，二选一）：
--   sqlite3 data/db/getjobs.db < docs/my-boss-config.sql
--   或：python -c "import sqlite3,pathlib; c=sqlite3.connect('data/db/getjobs.db'); c.executescript(pathlib.Path('docs/my-boss-config.sql').read_text(encoding='utf-8')); c.commit()"
--
-- 前提：项目已至少启动过一次，让 schema.sql 建表、默认配置初始化器写入 id=1 行。
-- 特性：幂等，可重复执行；只覆盖 boss_config 表 id=1 这一行，不影响其他表。
--       多行文本用 char(10) 拼接，避免 git 换行符规范化（* text=auto）破坏换行。

UPDATE boss_config SET
    keywords               = '[Java,Java开发工程师,全栈开发工程师,AI应用开发工程师]',
    city_code              = '深圳',
    industry               = '[互联网,互联网/AI,电子商务,计算机软件]',
    job_type               = '不限',
    experience             = '[3-5年,5-10年]',
    degree                 = '[大专,本科]',
    salary                 = '[不限,10-20K,20-50K]',
    scale                  = '[20-99人,100-499人,500-999人,1000-9999人,10000人以上]',
    stage                  = '[不限,不限]',
    dead_status            = '["2周内活跃","本月活跃","2月内活跃","半年前活跃"]',
    say_hi                 = '您好！5年Java后端，现做保险再保核心系统。主导过支付体系建设（微信支付V3三种下单、RSA证书轮换、回调验签幂等入账、通联资金托管）；有ERP与WMS经验：主导ERP仓储、胚布、RFID接口与财务核算，WMS入库/盘点/发运吞吐提升3倍；熟悉Spring Cloud Alibaba、MySQL慢SQL优化、Redis、RocketMQ、分布式事务；有亚马逊平台SPI对接经验。方便聊一下吗？',
    repeat_chat_messages   = '对于这个岗位有什么技术需求呢？' || char(10) || '我可以把我的简历发给您看看吗？',
    wait_time              = 10,
    debugger               = 0,
    expected_salary_min    = 12,
    expected_salary_max    = 50,
    enable_ai              = 0,
    send_img_resume        = 0,
    allow_repeat_chat      = 0,
    filter_dead_hr         = 1,
    updated_at             = datetime('now')
WHERE id = 1;
