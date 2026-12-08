# PROJECT_GUIDE —— Get Jobs 项目说明书（面向 AI 编码代理）

> 本文件是给 AI 编码助手 / 新加入的工程师看的「操作手册」。目标：在不读完整仓库的情况下，
> 知道**项目怎么跑、代码在哪、数据怎么流、哪些地方不能乱改**。
>
> 项目定位：本地单人使用的求职自动化工具。用 Playwright 驱动真实 Chrome，登录 Boss 直聘等平台，
> 按配置筛选岗位并自动打招呼/发图片简历。**非商业用途**（PolyForm Noncommercial 1.0.0）。

---

## 1. 技术栈（2026-12 现状）

| 层 | 技术 | 版本/说明 |
| --- | --- | --- |
| 语言/运行时 | Java | 21（必须，`pom.xml` 的 `java.version`） |
| 构建 | **Maven** | 3.9.x；已从 Gradle 迁出，仓库内不再有 Gradle 文件 |
| 后端框架 | Spring Boot | 3.5.16（`spring-boot-starter-parent`） |
| 持久层 | MyBatis-Plus + JdbcTemplate | 3.5.9；大量统计/迁移 SQL 直接走 JDBC |
| 数据库 | **SQLite 文件库（嵌入式）** | `jdbc:sqlite:./data/db/getjobs.db`；目录由 `SqliteStorageEnvironmentPostProcessor` 启动前创建 |
| 浏览器自动化 | Playwright Java + Patchright | playwright-java 1.62.0；driver 用 patchright-core 1.62.1（反检测） |
| 前端 | Next.js 16 / React 19 | 静态导出（`output: 'export'`），产物复制到 `src/main/resources/dist` |
| 实时进度 | SSE | `/api/boss/stream` 等，前端 EventSource 订阅 |

端口：后端 `9527`；若存在前端产物，额外在 `6866` 也提供同一套静态页（`StaticServerConfiguration`）。

---

## 2. 快速开始（命令即事实）

前置：JDK 21；可选 Node.js 18+（只在构建/运行前端、装配 patchright driver 时需要）。

```bash
# 1) 启动（嵌入式 SQLite，自动建库建表，什么都不用准备）
mvn spring-boot:run
# 关闭启动时自动弹浏览器 / 关闭浏览器引擎初始化（CI、远程验证用）
mvn spring-boot:run -Dspring-boot.run.arguments="--app.ui.open-browser=false --app.playwright.auto-init=false"

# 2) 打包 + 运行
mvn -DskipTests package
java -jar target/get-jobs.jar --app.ui.open-browser=false

# 3) 构建前端（首次需要 cd front && pnpm install）
mvn -Pfrontend -DskipTests package

# 4) 装配 patchright 反检测 driver（需要 npm 网络）
mvn -Ppatchright-driver generate-resources

# 5) 测试
mvn test
```

访问：<http://localhost:9527/>（管理页）、<http://localhost:9527/api/health>（健康检查）、
<http://localhost:9527/actuator/health>（Actuator）。

> Maven 仓库国内加速：项目自带 `.mvn/settings.xml`（阿里云镜像），
> 由 `.mvn/maven.config` 自动加载，**不需要改用户全局 `~/.m2/settings.xml`**。
> `.mvn/jvm.config` 固定 UTF-8 与 IPv4，避免 Windows 上代理/TUN 解析超时。

---

## 3. 目录地图

```
.
├── pom.xml                      Maven 构建（唯一构建入口）
├── .mvn/                        Maven 项目级配置（镜像 / JVM 参数）
├── scripts/
│   └── install-patchright-driver.mjs   下载 patchright-core 并装配成 playwright 可识别目录
├── src/main/java/com/getjobs/
│   ├── GetJobsApplication.java  启动类（@EnableScheduling / @EnableAsync）
│   ├── application/             ── Web 应用层：HTTP、配置、数据访问 ──
│   │   ├── controller/          11 个 REST 控制器（见 §5 API 表）
│   │   ├── service/             业务服务：BossService（1190 行，核心）、ConfigService、AiService…
│   │   ├── mapper/              MyBatis-Plus Mapper（全部继承 BaseMapper，无 XML）
│   │   ├── entity/              17 张表的实体
│   │   ├── init/                启动初始化：默认页面配置、Cookie 种子、运行时配置、智联选项
│   │   └── config/              CORS、异步线程池、静态资源、启动 Runner、MapperScan
│   └── worker/                  ── 平台自动化层（Playwright）──
│       ├── manager/PlaywrightManager.java   2071 行：浏览器生命周期、登录态、Cookie、CDP
│       ├── boss/                Boss.java（1858 行，主流程）、BossChatNavigator、Locators、BossConfig
│       ├── liepin/ zhilian/ job51/          其它平台实现
│       ├── service/             平台任务编排（BossJobService 等，实现 JobPlatformService）
│       ├── dto/                 JobProgressMessage（SSE 消息体）
│       └── utils/               Job、PlaywrightUtil、JobUtils、Constant、Bot（企微推送）
├── src/main/resources/
│   ├── application.yaml         端口、SQLite 数据源、初始化、自定义开关、日志
│   ├── db/schema.sql            全量建表 + 种子（每次启动重放，必须幂等）
│   ├── defaults/page-config.json 全新库的页面默认配置（四平台 + AI + Boss 黑名单）
│   ├── dist/                    前端构建产物（gitignore，由 -Pfrontend 生成）
│   └── images/ banner.txt …
├── src/test/java/               单元测试（SQLite 临时文件库 + Mockito，不启动 Spring）
├── front/                       Next.js 管理页（pnpm / React 19）
├── doc/ docs/                   设计与使用文档
└── start-local.ps1              Windows 一键启动（检查 JAVA_HOME 后 mvn spring-boot:run）
```

---

## 4. 运行时架构

```
浏览器 (Next.js 静态页, 9527/6866)
        │  fetch /api/**
        ▼
Spring MVC Controller ──► Service ──► Mapper (MyBatis-Plus) ──┐
        │                              JdbcTemplate / JDBC ──┤──► SQLite 文件库 data/db/getjobs.db
        │ SSE (/api/{platform}/stream)                        │
        ▼                                                     │
JobPlatformService (BossJobService …)                         │
        │  callOnPlaywright(...)   ← 所有页面操作必须在这个专用线程上
        ▼
PlaywrightManager ──► Patchright Node driver ──► 本机 Chrome（持久化 user-data：browser-data/）
        │
        └──► Boss.java：搜索 → 滚动加载 → 逐卡点击 → 解析 detail.json → 过滤 → 打招呼
```

### 四个必须遵守的线程/状态约束

1. **Playwright 单线程**：任何 `Page`/`Locator` 操作都必须经 `PlaywrightManager.callOnPlaywright(...)` /
   `runOnPlaywright(...)`。跨线程直接操作会随机报 `TargetClosedError`、导航 `ERR_ABORTED`。
2. **任务互斥**：`BossJobService.isRunning` 是 `volatile`；重复启动返回 `already_running`，
   停止有 15s 看门狗强制复位。
3. **登录态**：`PlaywrightManager.isLoggedIn(platform)` 由登录监控定时刷新；Cookie 落库到 `cookie` 表
   （内存模式重启后为空，需要重新扫码）。
4. **风控**：每个岗位之间按 `boss_config.wait_time`（默认 10s）停顿；检测到安全验证页会暂停等待人工滑块。

---

## 5. API 一览（后端）

| 前缀 | 关键接口 | 说明 |
| --- | --- | --- |
| `/api/health` | GET | 存活检查，返回 `{status:UP}` |
| `/api/boss` | GET `/stream`、POST `/start`、POST `/stop`、GET `/status`、POST `/logout` | Boss 任务与 SSE 进度 |
| `/api/boss` | GET `/list`、GET `/stats` | 投递记录分页与统计图表（支持状态/城市/薪资等筛选） |
| `/api/boss/config` | GET/PUT、GET `/options/{type}`、GET/POST/DELETE `/blacklist`、POST `/resume-image` | Boss 配置、筛选字典、黑名单、图片简历 |
| `/api/ai` | GET/POST `/config` | AI 技能介绍 + 提示词 |
| `/api/config` | GET、GET `/{key}`、PUT `/{key}`、POST | 通用键值配置（BASE_URL/API_KEY/MODEL/HOOK_URL…） |
| `/api/cookie` | 读写各平台 Cookie | |
| `/api/liepin`、`/api/zhilian`、`/api`（51job/Job） | 各自任务与数据接口 | 结构类似 Boss |
| `/api/playwright` | 登录、截图、导航等调试接口 | 需谨慎调用 |
| `/actuator/health` | GET | Spring Boot Actuator |

---

## 6. 关键数据流：Boss 投递

入口：`BossController#start` → `BossJobService#executeDelivery` → `PlaywrightManager.callOnPlaywright(boss::execute)`
→ `Boss#postJobByCity(cityCode)`。

```
execute()
 ├─ prepare()                       加载黑名单、清理本轮结果
 ├─ for city in config.cityCode:
 │    getSearchUrl(city)             buildSearchUrl：city/jobType/salary/experience/degree/scale/industry/stage
 │    for keyword in config.keywords:
 │      openJobListWithRetry        进列表页 → 滚动到底（最多 300 轮）→ 统计卡片数
 │      for each card:
 │        click → waitForResponse(/wapi/zpgeek/job/detail.json)
 │        processJobDetailJsonAndInsert  解析 JSON、黑名单/HR 活跃过滤、按 encrypt_id 去重入库
 │        内存过滤：职位黑名单 → HR 活跃（含"年"视为不活跃）→ 公司黑名单 → 招聘者黑名单
 │        resumeSubmission(job)
 │          ├─ debugger=true → 只遍历不投递
 │          ├─ 打开详情页 → 找「立即沟通/继续沟通」
 │          ├─ 继续沟通：allow_repeat_chat=false 则跳过；true 则随机一条 repeat_chat_messages
 │          ├─ AI：enable_ai=true 且有 JD → AiService 生成招呼语（返回 false 则跳过该岗位）
 │          ├─ 输入招呼语 → 点发送 → 可选发图片简历（send_img_resume）
 │          └─ 回写 boss_data.delivery_status = 已投递 / 投递失败
 └─ 结果列表返回给 SSE / 统计接口
```

**配置链路**：`boss_config` 行 → `BossService#loadBossConfig()` → `BossConfig`（中文名/代码统一转 code，
`toCodes`；空字典时退化为 `"0"` 不限）→ `Boss.buildSearchUrl()`。

**状态机**（`boss_data.delivery_status`）：`未投递`（默认）→ `已投递` | `投递失败`；
被过滤的岗位直接入库为 `已过滤`。

---

## 7. 数据模型（SQLite 文件库）

| 表 | 用途 | 关键点 |
| --- | --- | --- |
| `boss_config` | Boss 单行配置 | 开关字段均为 0/1；列表用 `[a,b]` 字符串存 |
| `boss_option` | 筛选字典（type + name + code） | 名称↔代码映射；缺字典会导致筛选退化为不限 |
| `boss_industry` | 行业字典 | |
| `boss_blacklist` | 黑名单（company/recruiter/job） | 子串匹配 |
| `boss_data` | 岗位快照 + 投递状态 | 去重键 `encrypt_id(+encrypt_user_id)` |
| `ai` | 技能介绍与提示词 | 单行 |
| `config` | 通用键值配置 | `config_key` 唯一索引 |
| `cookie` | 各平台登录 Cookie | `platform` 唯一索引 |
| `job51_*` / `liepin_*` / `zhilian_*` | 其它平台配置/数据/字典 | 结构类似 |
| `default_page_config_seed` | 默认配置只加载一次的标记 | 不要手工删 |

完整 DDL：`src/main/resources/db/schema.sql`。改表结构时**同时**改这里和对应 `@TableName` 实体；
SQL 保持 SQLite 方言（`AUTOINCREMENT`、`PRAGMA table_info`、`substr()` 等，统计代码里大量使用）。

### 持久化与初始化顺序（改这块必读）

- **数据文件**：`data/db/getjobs.db`，随进程重启保留（投递卡片、配置、Cookie、字典全部持久化）。
  `data/db/` 在 `.gitignore` 里，因为投递记录含公司与 HR 信息。
- **目录创建**：`SqliteStorageEnvironmentPostProcessor`（注册在 `META-INF/spring.factories`）在
  环境准备阶段 `Files.createDirectories`。它必须是 `Ordered.LOWEST_PRECEDENCE` ——
  若排到 `HIGHEST_PRECEDENCE + 10`，会和 `ConfigDataEnvironmentPostProcessor` 抢跑，
  此时 `application.yaml` 还没解析，读不到 `spring.datasource.url`，目录就不会被创建
  （表现为 `path to './data/db/getjobs.db' does not exist`）。
- **建表**：`spring.sql.init.mode: always` + `classpath:db/schema.sql`。所有语句必须幂等
  （`CREATE TABLE IF NOT EXISTS` / `INSERT ... SELECT ... WHERE NOT EXISTS`），因为每次启动都重放。
  改表结构时同步改 `schema.sql` 与对应 `@TableName` 实体。
- **种子只在空库写入**：`DefaultPageConfigInitializer` 用 `default_page_config_seed` 标记，
  `RuntimeConfigSeedInitializer` 只补 `config` 表缺失的键 —— 所以页面上的修改不会被重启覆盖。
  **不要**把这两处改成无条件 upsert。
- **连接池固定 `maximum-pool-size: 1`**：SQLite 同一时刻只允许一个写者，串行化可避免
  `SQLITE_BUSY`；本地单人场景完全够用，**不要为了“性能”调大**。
- **临时不落盘**：`--spring.datasource.url=jdbc:sqlite:file:getjobs-mem?mode=memory&cache=shared`
  （该 URL 会被 post-processor 自动跳过，不做目录 IO）。

---

## 8. 构建产物与静态资源

- 前端构建：`front` → `next build`（输出 `front/out`）→ `node front/scripts/copy-dist.mjs`
  → `src/main/resources/dist`。`-Pfrontend` 已封装这两步。
- 后端同时从 **文件系统**（`src/main/resources/dist`）和 **classpath**（`dist/`）读取静态资源，
  所以 `mvn spring-boot:run` 与 `java -jar` 都能打开管理页。
- `dist` 与 `builder-data` 等运行时目录都在 `.gitignore`，不要提交。
- 页面里写死的后端地址来自 `front/server.config.js`（`http://localhost:9527`），
  改端口要同步改这里并重新构建前端。
- `src/main/resources/dist` 体积较大（含 `_next/static`），打包时会被放进 jar，属预期行为。

---

## 9. 关键约定 / 常见坑

1. **不要引入 Gradle**。构建、依赖、profile 全部在 `pom.xml`；前端与 driver 通过 Maven profile 驱动。
2. **不要用 H2 换掉 SQLite**：仓库里大量 JDBC 代码是 SQLite 方言（`PRAGMA`、`AUTOINCREMENT`、
   `substr`、`INSERT OR REPLACE` 语义），换库需要重写 `BossService`/`Job51Service` 等 2000+ 行 SQL。
   要“无数据库文件”用当前的内存 URL 即可。
3. **端口 9527 不是随便选的**：9679 落在 Windows Hyper-V 保留段，绑不上。
4. **Playwright driver**：优先 `target/patchright-driver`，其次 `build/patchright-driver`。
   找不到时退回官方 driver（可用但反检测弱）。`PLAYWRIGHT_NODEJS_PATH` 由代码自动探测本机 node 注入。
5. **启动不该被浏览器拖死**：`StartupRunner` 已改成「Playwright 初始化失败只告警」，
   新增启动逻辑不要重新抛异常阻断启动。
6. **SSE**：`SseEmitter(0L)` 永不超时，30s 心跳；发送失败要清理 emitter，否则内存泄漏。
7. **日志**：`./target/logs/get-jobs.log`，滚动 10MB × 30 天。
8. **测试**：`src/test` 是纯单元测试（临时 SQLite 文件 + Mockito），不要在里面启动 Spring 上下文
   （会拉起 Playwright/Chrome）。
9. **个人数据**：`browser-data/`（登录态）、`cookies/`、`db/`、`data/boss/resume/` 一律不能提交。

---

## 10. 常见改动 Recipe

| 需求 | 改哪里 |
| --- | --- |
| 新增 Boss 筛选项 | `Boss.buildSearchUrl` 加参数 → `boss_config` 加列 + 实体 → 前端表单 → `schema.sql` |
| 新增过滤规则（如薪资/关键词） | `Boss.postJobByCity` 的过滤段（拿 `detailResp` JSON 字段判断），并在 `processJobDetailJsonAndInsert` 标记状态 |
| 新增平台 | 复制 `worker/boss` 结构 + `worker/service/XxxJobService` 实现 `JobPlatformService` + Controller + 表 |
| 改 AI 提示词 | 前端 `/ai-config` 或 `ai` 表；模板在 `Boss.buildDefaultPrompt` |
| 改页面上限/节流 | `Boss.postJobByCity` 的 300 轮上限、`pauseBetweenJobs()`、`resolveWaitTimeSeconds()` |
| 加接口 | `application/controller` 新建 `@RestController`，业务放 `application/service`，SQL 优先 MyBatis-Plus |

---

## 11. 启动验证清单（改完必跑）

```bash
curl -s http://localhost:9527/api/health              # {"status":"UP",...}
curl -s http://localhost:9527/api/boss/config         # Boss 配置行（首次启动已注入默认值）
curl -s http://localhost:9527/api/boss/config/options/city
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:9527/     # 200（管理页 index.html）
```

日志里应出现：`已加载默认页面配置`、`HikariPool ... Start completed`、`Tomcat started on port 9527`。
若出现 `未找到静态资源目录`，说明 `src/main/resources/dist` 未构建，执行 `mvn -Pfrontend package`。
