# 🚀 快速开始

只需 5 分钟，带你完成从环境搭建、启动到首次自动投递的全流程。

---

## 1. 环境准备

在开始之前，请确保你的本地计算机满足以下环境要求：

| 组件 | 版本要求 | 下载与配置说明 |
| :--- | :--- | :--- |
| **操作系统** | Windows 10/11 / macOS / Linux | 需具备桌面浏览器图形环境（用于扫码与自动化交互） |
| **JDK** | **JDK 21** 及以上 | 推荐 [Eclipse Temurin JDK 21](https://adoptium.net/temurin/releases/?version=21) |
| **Node.js** | 18+（可选） | 仅构建管理页面 / 装配 patchright driver 时需要 |
| **构建工具** | Maven 3.9.x | 项目根目录的 `pom.xml` 即构建入口 |
| **浏览器环境**| Chrome / Chromium | 程序会自动判断操作系统并自动匹配下载驱动 |

::: danger ❌ 核心警告：禁止服务器部署 & 关闭代理
1. **不要在云服务器（如阿里云、腾讯云等机房 IP）运行**：各大招聘网站对机房 IP 设有极其严格的风控盾，服务器 IP 无法获取正常岗位数据。
2. **务必关闭国外代理/科学上网**：招聘平台多部署在国内，开启系统代理会导致页面加载超时或验证码频繁触发。
:::

---

## 2. 拉取项目源码

使用 Git 克隆主仓库代码到本地：

```bash
git clone https://github.com/loks666/get_jobs.git
cd get_jobs
```

---

## 3. 数据库：嵌入式 SQLite（零配置 + 持久化 ⭐）

项目使用**文件型 SQLite**，首次启动不需要下载 `getjobs.db`，也不需要任何数据库服务：

- 数据文件：`data/db/getjobs.db`（启动时自动创建目录，`SqliteStorageEnvironmentPostProcessor` 负责）；
- 表结构：启动时重放 `src/main/resources/db/schema.sql`，全部幂等语句，老库升级不会丢数据；
- 持久化范围：投递卡片（`boss_data`）、四平台配置、登录 Cookie、黑名单、`boss_option` 字典；
- 备份 = 复制 `data/db/getjobs.db`；清空 = 停服务后删掉该文件；
- 密钥可用根目录 `.env`（`BASE_URL / API_KEY / MODEL / HOOK_URL`），只在数据库缺该键时导入。

::: tip 💡 筛选字典已内置全量
`db/boss-options.sql` 在每次启动时导入 Boss 官方字典（1278 条）：

| 类型 | 条数 | 来源 |
| --- | --- | --- |
| 城市 | 375 | `wapi/zpgeek/search/condition.json` |
| 经验 / 学历 / 薪资 / 规模 / 融资 | 8 / 8 / 7 / 7 / 9 | 同上 |
| 行业 | 30 | 同上 |
| 职位分类 | 834 | `wapi/zpCommon/data/position.json` |

页面下拉框直接可选，不用再手工补表。自己加的项不会被启动脚本覆盖（都是
`INSERT ... WHERE NOT EXISTS`）。
:::

::: warning 想临时跑一次不落盘
把 `application.yaml` 的 `spring.datasource.url` 换成
`jdbc:sqlite:file:getjobs-mem?mode=memory&cache=shared`，进程退出即清空。
:::

---

## 4. 准备图片简历（可选）

如果你希望在 Boss 直聘打招呼后**自动附带发送个人简历图片**：

1. 将你的简历导出为单张 JPG / PNG 图片（≤ 10MB）。
2. 在管理页「Boss直聘 → 图片简历」处直接上传（后端保存到 `data/boss/resume/`，不写进 jar）。
3. 打开「发送图片简历」开关即可。

---

## 5. 启动与使用

### 启动后端服务

在项目根目录执行：

::: code-group
```bash [Maven 启动]
mvn spring-boot:run
```

```bash [打包后运行]
mvn -DskipTests package
java -jar target/get-jobs.jar
```

```bash [直接运行主类]
# 也可以用 IntelliJ IDEA 打开项目，找到并直接运行：
# src/main/java/com/getjobs/GetJobsApplication.java
```
:::

启动成功后访问 <http://localhost:9527/>（管理页）与 <http://localhost:9527/api/health>（健康检查）。

> 自动化验证 / 无桌面环境可加参数跳过浏览器：
> `--app.ui.open-browser=false --app.playwright.auto-init=false`

### 访问前端控制面板

- 管理页面已随 jar 打包，直接访问 `http://localhost:9527/` 即可（前端产物也会在 6866 端口提供一份）。
- 在网页控制台中进行关键词配置、薪资限定、扫码登录平台，随后点击**“开始投递”**即可。

投递日志与运行情况可在页面中实时查看：

<p align="center">
  <img src="/images/运行日志.png" alt="运行日志" style="border-radius: 8px; border: 1px solid var(--vp-c-divider);" />
</p>
