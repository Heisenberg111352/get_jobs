# Boss 直聘业务文档

> 范围：**只覆盖 Boss 直聘（zhipin.com）**。猎聘 / 智联 / 51job 不在本文档内。
> 代码基线：`worker/boss/Boss.java`（1858 行）、`worker/manager/PlaywrightManager.java`、
> `application/service/BossService.java`、`application/controller/Boss*Controller.java`、
> `worker/service/BossJobService.java`。

---

## 1. 业务目标与边界

**做什么**：用真实 Chrome（Playwright + Patchright 反检测）登录 Boss 直聘，按「城市 × 关键词」搜索岗位，
逐个打开岗位详情，按规则过滤，自动点击「立即沟通」并发送招呼语（可 AI 生成），可选追加图片简历，
最后把岗位快照和投递状态写入数据库并输出统计。

**不做什么**：
- 不破解验证码；遇到滑块/安全验证会暂停，等人工在浏览器里完成。
- 不做多账号、不做并发投递；单机、单账号、串行。
- 不保证投递成功率：平台改版、风控、账号状态都会影响结果。

**使用前提**：本机安装 Chrome、Node.js（patchright driver 需要）、JDK 21；首次使用需在管理页扫码登录 Boss。

---

## 2. 核心名词

| 名词 | 含义 |
| --- | --- |
| 岗位卡片 | 搜索结果列表里的 `li.job-card-box`，只含标题/公司/薪资等摘要 |
| 详情 JSON | 点击卡片后 Boss 前端请求 `/wapi/zpgeek/job/detail.json` 返回的完整岗位数据 |
| `encryptId` | 岗位加密 ID，详情页 URL 的一部分，也是 `boss_data` 去重键之一 |
| `encryptUserId` | 招聘者（Boss/HR）加密 ID，与 `encryptId` 组合去重 |
| JD | `jobInfo.postDescription`，职位描述全文，AI 打招呼的输入 |
| 立即沟通 / 继续沟通 | 详情页按钮文案；后者表示此前已与该 HR 建立过会话 |
| 活跃状态 | `bossInfo.activeTimeDesc`，如「今日活跃」「3日内活跃」「本月活跃」「半年前活跃」 |

---

## 3. 配置项（`boss_config` 单行表）

| 字段 | 类型 | 业务含义 | 实际行为 |
| --- | --- | --- | --- |
| `debugger` | 0/1 | 调试模式 | 1 = 只遍历、过滤、入库，**不点沟通不发送** |
| `wait_time` | 秒 | 岗位间停顿 | 正常模式随机 `[wait_time/2, wait_time]`；调试模式固定 `wait_time`；默认 10s |
| `keywords` | 列表字符串 | 搜索关键词 | 每个城市下按顺序逐个关键词搜索；`["大模型","Python","Java"]` |
| `city_code` | 名称/代码列表 | 城市 | 外层循环，每个城市跑一遍全部关键词 |
| `industry` | 列表 | 行业 | 拼进搜索 URL (`industry=`) |
| `job_type` | 单值 | 职位类型 | 拼进 URL (`jobType=`)，空则「不限」 |
| `experience` | 列表 | 工作经验 | 拼进 URL (`experience=`) |
| `degree` | 列表 | 学历 | 拼进 URL (`degree=`) |
| `salary` | 列表 | 薪资区间 | 拼进 URL (`salary=`) |
| `scale` | 列表 | 公司规模 | 拼进 URL (`scale=`) |
| `stage` | 列表 | 融资阶段 | 拼进 URL (`stage=`) |
| `say_hi` | 文本 | 默认招呼语 | AI 关闭/失败/为空时的兜底文案 |
| `enable_ai` | 0/1 | AI 生成招呼语 | 1 = 每个岗位调用一次大模型（有 JD 才调用） |
| `send_img_resume` | 0/1 | 发送图片简历 | 招呼语发送成功后，在聊天框上传并发送图片 |
| `allow_repeat_chat` | 0/1 | 允许对「继续沟通」的 Boss 再发消息 | 0 = 跳过已沟通岗位；1 = 进入会话发跟进消息 |
| `repeat_chat_messages` | 多行文本 | 跟进消息池 | 每行一条，随机取一条；全空则跳过该岗位 |
| `filter_dead_hr` | 0/1 | 过滤不活跃 HR | 开启后，`activeTimeDesc` 含「年」视为不活跃 |
| `dead_status` | 列表 | 不活跃状态定义 | **目前未参与判断**（只有 `contains("年")` 生效） |
| `expected_salary_min/max` | 数字（K） | 期望薪资 | **目前只入库/展示，投递链路未使用**（见 §10 已知缺口） |

> 名称/代码转换：`BossService.toCodes(type, name)` 依赖 `boss_option` 字典；
> 字典缺失时统一退化为 `"0"`（不限），搜索仍能跑，但筛选条件不生效。
> 默认只带 `上海(101020100)` 一条城市字典，其它城市需要自行补 `boss_option`（该表现在会持久化）。

---

## 4. 搜索 URL 构建

`Boss.buildSearchUrl(config, cityCode)` 生成：

```
https://www.zhipin.com/web/geek/jobs
  ?city=<code>
  &jobType=<code>
  &salary=<code1,code2>
  &experience=<code1,code2>
  &degree=<code1,code2>
  &scale=<code1,code2>
  &industry=<code1,code2>
  &stage=<code1,code2>
```

最后再追加 `&query=<URLEncoder(keyword)>`。

策略：默认直接导航到拼好的 URL；`USE_UI_SEARCH=false`，即不走「首页搜索框逐字输入」的拟人路径。
原因：UI 搜索只能带关键词和首页城市，其余筛选仍要靠 URL 二次跳转，收益低。

---

## 5. 列表加载与遍历

1. `openJobListWithRetry`：进列表页，最多重试，检测是否被弹到安全验证页。
2. 滚动加载：最多 **300 轮**，每轮 `scrollBy(0, innerHeight*1.5)`；
   - footer 可见且连续 2 轮无新增 → 判完；
   - 连续 8 轮无新增 → 判完（部分版式没有 footer）；
   - 失效对象异常（frame 重建）容忍 20 次。
3. 回到顶部，按 `li.job-card-box` 计数逐个点击。
4. 点击时 `waitForResponse(/wapi/zpgeek/job/detail.json)` 捕获详情 JSON；
   第一个卡片默认已展开不会发请求，所以先点第二张再点回第一张。
5. 每个岗位结束调用 `pauseBetweenJobs()` 降速（默认 5–10s 随机）。

---

## 6. 详情解析与入库

`processJobDetailJsonAndInsert(body)` 把 JSON 映射到 `boss_data`：

| JSON 路径 | 字段 |
| --- | --- |
| `zpData.jobInfo.encryptId` | `encrypt_id` |
| `zpData.jobInfo.encryptUserId` / `bossInfo.encryptUserId` / `bossInfo.encryptBossId` | `encrypt_user_id` |
| `jobInfo.jobName` | `job_name` |
| `jobInfo.salaryDesc` | `salary`（可能是 `20-50K·16薪`、`200-300元/天`） |
| `jobInfo.locationName` | `location` |
| `jobInfo.experienceName` | `experience` |
| `jobInfo.degreeName` | `degree` |
| `jobInfo.postDescription` | `job_description` |
| `jobInfo.jobStatusDesc` | `recruitment_status` |
| `jobInfo.address` | `company_address` |
| `brandComInfo.brandName` | `company_name` |
| `brandComInfo.industryName` | `industry` |
| `brandComInfo.stageName` | `financing_stage` |
| `brandComInfo.scaleName` | `company_scale` |
| `brandComInfo.introduce` | `introduce` |
| `bossInfo.name` | `hr_name` |
| `bossInfo.title` | `hr_position` |
| `bossInfo.activeTimeDesc` | `hr_active_status` |
| `encryptId` 拼接 | `job_url = https://www.zhipin.com/job_detail/{encryptId}.html` |

去重：`encrypt_id + encrypt_user_id` 同时存在时按两者查重，否则仅按 `encrypt_id` 查重；已存在则不重复入库。
（注意：同一岗位在不同关键词下会重复点击，查重只省掉「入库」，不省点击成本。）

---

## 7. 过滤链（投递前）

顺序固定，命中即 `continue`（跳过该岗位）：

1. **职位黑名单**：`job_name` 包含任一 `type=job` 的值（如「外包」「驻场」「视觉」「设计」）。
2. **HR 不活跃**：`filter_dead_hr=1` 且 `activeTimeDesc` 包含「年」。
3. **公司黑名单**：`company_name` 包含任一 `type=company` 的值。
4. **招聘者黑名单**：`hr_position` 包含任一 `type=recruiter` 的值（如「猎头」）。

```text
注意：过滤发生在「点击卡片、拿到详情 JSON」之后，
      被过滤的岗位仍会入库，状态标为「已过滤」。
      也就是说：过滤是「省掉打招呼」，不是「省掉点击」。
```

---

## 8. 投递动作链

`resumeSubmission(keyword, job)`：

1. `debugger=1` → 直接返回（只遍历）。
2. 找 `a.more-job-btn`，取 `href`（必须 `/job_detail/` 开头），拼详情页 URL。
3. 新标签页打开详情页，最多 5 次轮询沟通按钮：
   - 文案含「继续沟通」且 `allow_repeat_chat=0` → 跳过（已沟通过）；
   - 文案含「立即沟通」，或「继续沟通」且允许 → 进入下一步。
4. `BossChatNavigator.open(...)` 打开聊天面板，拿到输入框。
5. 招呼语选择：
   - 继续沟通：`repeat_chat_messages` 随机一条（无可用文案则跳过）；
   - 首次沟通 + `enable_ai=1` + JD 非空：调 AI。AI 返回独立 `false`（允许引号/句号）→ **跳过该岗位**；
     AI 异常或空 → 回退 `say_hi`；
   - 否则：`say_hi`。
6. 写入输入框（`textarea` 用 `fill`，contenteditable 用 `innerText + input 事件`）。
7. 点发送（`div.send-message` / `button.btn-send`），1s 后视为成功。
8. `send_img_resume=1` 且发送成功：走图片上传/发送流程（最长确认 45s）。
9. 关闭详情页；按 `encryptId` 回写 `boss_data.delivery_status`：`已投递` 或 `投递失败`。
10. 成功投递的岗位加入本次结果列表（SSE 汇总用）。

**AI 提示词**：`ai.prompt` 支持 `String.format` 占位符，顺序固定：
`%s = introduce`、`%s = keyword`、`%s = jobName`、`%s = jd`、`%s = sayHi`。
未配置 prompt 时使用内置模板（≤60 字）。

**图片简历**：`POST /api/boss/config/resume-image`（multipart，≤10MB，png/jpg/gif），
存到 `data/boss/resume/resume.<ext>`（不写 jar）；`GET /api/boss/config/resume-image/content` 预览。

---

## 9. 数据与统计

- 列表：`GET /api/boss/list?statuses=&location=&experience=&degree=&minK=&maxK=&keyword=&filterHeadhunter=&page=&size=`
  - `statuses`：`未投递 / 已投递 / 已过滤 / 投递失败`
  - 薪资区间按 `parseSalary` 解析出的中位数判断（面议/不可解析视为不通过）
  - `filterHeadhunter=true`：`hr_position` 为空或不含「猎头」
- 统计：`GET /api/boss/stats`，KPI（总数/已投递/未投递/已过滤/失败/平均中位 K）+ 图表
  （状态、城市 TOP10、行业 TOP10、公司 TOP10、经验、学历、薪资桶、按日趋势、HR 活跃）。
- 薪资解析：支持 `15-25K`、`15K`、`200-300元/天`、`·16薪`，年包 = 中位数 × 月数。

---

## 10. 已知缺口（文档必须如实记录）

| # | 缺口 | 证据 | 影响 |
| --- | --- | --- | --- |
| 1 | 期望薪资未参与投递过滤 | `Boss.isSalaryNotExpected()` 定义后无调用（`Boss.java:1565`） | 薪资不符的岗位仍会被打招呼 |
| 2 | `dead_status` 未生效 | 仅 `filterDeadHr && activeTimeDesc.contains("年")` | 无法区分「半年前活跃」和「年前活跃」，也无法按「3 日内」筛选 |
| 3 | 猎头过滤只在统计接口 | `BossService` 查询用 `hr_position like '%猎头%'`；投递链路无此规则 | 默认黑名单里只有一条 `recruiter=猎头`，靠黑名单兜底 |
| 4 | 黑名单自动学习未接线 | `Boss.updateBlacklistFromChats()` 无调用方 | README 所说「投递结束自动更新黑名单」实际不生效 |
| 5 | 无断点续投 | 任务中断后从头开始 | 关键词多、岗位多时重复点击成本高 |
| 6 | 跨关键词重复点击 | 只在入库层去重 | 同一岗位被多个关键词命中会重复打开详情 |
| 7 | 投递卡片无导出/清理策略 | `/api/boss/list` 只有分页查询 | `data/db/getjobs.db` 会持续增长，长期跑需要归档与清理（见 §11） |
| 8 | 字典依赖人工维护 | `toCodes` 缺字典退化为「0」 | 默认只识别上海，其它城市/薪资/经验筛选不生效 |
| 9 | 单账号串行 | `PlaywrightManager` 单上下文、`BossJobService` 单任务 | 无法并行，长任务期间不能跑别的平台 |

---

## 11. 业务优化建议（按投入产出排序）

### P0｜把「筛选」做深：从 4 条规则到多维打分

现状：URL 上能带 8 个筛选项，但落地后本地只过滤 4 条（职位/公司/招聘者黑名单 + HR 含「年」）。
结果是大量不合适的岗位仍被点开、打招呼。建议加一层**岗位评分/硬过滤**（拿到详情 JSON 后、点沟通前执行）：

| 维度 | 数据来源 | 规则示例 |
| --- | --- | --- |
| 薪资 | `jobInfo.salaryDesc` | 复用 `isSalaryNotExpected()`：岗位最高薪 < 期望下限 → 跳过；岗位最低薪 > 期望上限 → 跳过；支持年包（`·16薪`）与日薪 |
| HR 活跃 | `bossInfo.activeTimeDesc` | 用 `dead_status` 白名单精确匹配：「今日活跃 / 3日内活跃 / 本周活跃」才投；「本月 / 半年前 / 年前」跳过 |
| 猎头/外包 | `bossInfo.title`、`brandComInfo`、JD | `title` 含「猎头/招聘专员」→ 跳过；JD 含「外包/驻场/人力外派/甲方驻场」→ 跳过 |
| JD 负向词 | `postDescription` | `996 / 大小周 / 单休 / 夜班 / 长期出差 / 加班` → 跳过或降权 |
| JD 正向词 | `postDescription` | `双休 / 五险一金 / 弹性 / 远程 / 股票` → 加分 |
| 公司质量 | `scaleName`、`stageName`、`industryName` | 规模 < 20 人跳过；融资阶段「未融资」跳过；行业黑名单 |
| 通勤 | `companyAddress` / `locationName` | 按区域白名单（如「浦东/徐汇」）或距离阈值 |
| 竞争度 | `jobInfo` 的投递人数/浏览数（若有） | 投递人数 > N 降权 |
| 重复度 | 本库 `company_name` | 同一公司当天已投 ≥ N 个岗位 → 跳过 |

落地位置：`Boss.postJobByCity` 卡片循环里，`processJobDetailJsonAndInsert` 之后、`resumeSubmission` 之前。
现有 `isSalaryNotExpected` 已经是可用实现，**接线即可**，是最高性价比的一步。

### P1｜把「打招呼」做准：AI 从“生成器”升级为“匹配器”

现状：AI 只返回一段文案或 `false`，没有结构化判断，无法解释为什么跳过，也无法统计话术效果。

建议：
1. 让模型返回 JSON：`{"match": 0-100, "reasons": ["技术栈匹配", "薪资偏低"], "greeting": "..."}`
   - `match < 阈值` → 跳过；`greeting` 为空 → 回退 `say_hi`；
   - 把 `match/reasons` 写入 `boss_data`（加两列），统计页可直接看“为什么没投”。
2. 提示词模板化：技能介绍拆成「技术栈 / 年限 / 行业 / 亮点」四段，按岗位 JD 只注入最相关的两段，
   控制 60–80 字，禁止 emoji 和夸张词。
3. 话术 A/B：`say_hi` 支持多条（每行一条）随机，记录使用的话术 ID，按回复率回选。
4. 频率与时段：Boss 每日打招呼上限约 150 次（README 实测），建议上午 9:30–11:30、下午 14:00–17:00 两段投放，
   单次任务上限可配置（如 60），避免一次性打满。

### P1｜把「过滤成本」降下来：先筛后点

现状所有过滤都在点击之后，点击是最大的时间与风控成本。建议：
- 列表卡片阶段做**轻量预筛**：标题/公司名/薪资文本（卡片上就有）先过滤一轮，
  明显不符的直接跳过，不再点开。
- 维护「本轮已处理 `encrypt_id` 集合」，跨关键词命中直接跳过（解决 §10-#6）。
- 被过滤岗位不必全部入库；只入库“命中过滤原因”的样本，减少 `boss_data` 噪音。

### P1｜把「黑名单」变成闭环

- 把 `updateBlacklistFromChats()` 接到任务结束钩子（`Boss.execute()` 结束后调用一次），
  实现 README 宣称的“被拒公司自动拉黑”。
- 增加**规则型黑名单**：`company_keyword`（如「XX 外包」）、`jd_keyword`、`salary_below`。
- 黑名单支持过期时间与命中次数（误杀可恢复）。

### P2｜把「稳定性」做扎实

- 断点续投：`boss_task_progress`（city, keyword, cardIndex, encryptId）落库，重启/中断后从断点继续。
- 失败重试队列：详情页打开失败、发送失败、图片上传超时分别退避重试（1/2/4 次）。
- 风控信号：连续 N 次 `verify` 跳转 → 自动暂停任务并通知（企微 `HOOK_URL` 已具备）。
- 详情接口解析容错：JSON 字段缺失时降级用卡片文本，不要整条 `continue`。

### P2｜把「效果」量化：投递 → 回复 → 面试漏斗

现在只有投递状态，没有回复结果。建议：
1. 任务结束后（或每日定时）打开 `https://www.zhipin.com/web/geek/chat`，抓取会话列表最后一条消息，
   标记 `replied` / `rejected` / `no_reply`，写回 `boss_data`。
2. 统计页增加漏斗：投递数 → 回复数 → 面试数 → 按关键词/城市/公司规模/话术分组。
3. 用回复率反哺筛选与话术（例如某关键词回复率 <2% 自动降权）。

### P2｜把「配置」变简单

- 字典自动同步：登录后调用 Boss 的筛选项接口（`/wapi/zpgeek/search/joblist.json` 的 `conditions`）
  把 city/experience/salary/scale/stage/industry 写入 `boss_option`，彻底解决字典为空的问题。
- 配置模板：内置「上海 Java 后端」「杭州大模型」等预设，一键切换。
- 投递记录现在落在 `data/db/getjobs.db`，建议补「导出 CSV / 归档旧记录」入口：
  卡片表只保留最近 N 天，历史按月份导出，避免长期运行后文件无限增长。

### P3｜合规与体验

- 严格限速：`wait_time` 不要低于 8s；单日总量、单公司上限、单 HR 上限都可配置。
- 只在用户手动点击「开始」后运行，不做定时无人值守批量投放。
- 图片简历默认关闭，首次使用引导用户确认内容无误（个人信息安全）。

---

## 12. 快速排障

| 现象 | 排查点 |
| --- | --- |
| 点击「开始」提示未登录 | `PlaywrightManager.isLoggedIn("boss")`；管理页扫码；`cookie` 表是否有记录（内存模式重启需重登） |
| 搜索条件不生效 | `boss_option` 字典是否缺失（`toCodes` 退化「0」）；看 `buildSearchUrl` 实际参数 |
| 岗位加载到 15 个就停 | footer 判定过早；`stableTries` 逻辑；确认窗口最大化 |
| 一直不投递 | `debugger=1`；薪资/黑名单过滤；沟通按钮文案变化（Locators 需更新） |
| 频繁弹滑块 | `wait_time` 太小；单次任务量太大；换时段 |
| AI 不生成 | `enable_ai=1` 且 JD 非空；`config` 表 `BASE_URL/API_KEY/MODEL`；模型是否兼容 OpenAI 格式 |
| 图片简历没发出去 | `data/boss/resume/` 是否有文件；上传接口是否 200；发送确认 45s 是否超时 |
