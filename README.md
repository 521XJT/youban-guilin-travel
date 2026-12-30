# 游伴 · 桂林智慧旅游服务平台

“游伴”是一个面向周末出行与桂林文旅场景的前后端分离原型项目，包含 Spring Boot 后端、Vue 3 管理后台、微信小程序源码、MySQL/H2 数据库脚本与合成演示数据。项目用于课程/竞赛作品展示、本地联调与二次开发，**不是已经过生产加固或上线认证的系统**。

## 仓库范围与数据声明

- 本仓库为整理后的单版本源码：后端、管理端、小程序、数据库脚本、文档与配置模板；不包含任何历史版本、提交压缩包、PPT/视频、构建产物、依赖缓存、真实数据库、上传文件、日志或密钥。
- **演示数据为合成/脱敏数据**：`database/seed.sql` 与 `backend/glt-api/src/main/resources/db/h2-data.sql` 中的姓名、账号、手机号、订单、日志、IP、邮箱等业务记录均为虚构或已脱敏内容，仅用于本地演示。
- **演示账号密码公开**：下文列出的后台/演示账号统一使用密码 `123456`（数据库仅保存 BCrypt 哈希）。这些是公开的本地演示凭据，严禁部署到公网或生产环境。
- 不包含真实高德/大模型/微信等服务的密钥、真实 AppID、真实用户 OpenID 或设备凭据。所有 `example.com`、RFC 5737 文档 IP、`touristappid` 与 `192.168.1.100` 等均为占位值。

## 功能概览

### 后端（Java 17 / Spring Boot 3.2.5 / MyBatis-Plus）

- Maven 多模块：`glt-common`、`glt-algorithm`、`glt-domain`、`glt-service`、`glt-api`。
- 22 个 REST 控制器，覆盖认证、景区/客流/游客画像、地图、商户与农户、商品、订单与结算、内容、小程序运营、系统管理、智能体，以及 JDBC/AJAX 教学演示。
- JWT 无状态登录 + 基于权限点的 RBAC（方法级 `@PreAuthorize`）；JWT 密钥必须从环境变量注入。
- 双运行档位：`dev`（MySQL 8.0）与 `h2`（H2 内存库 MySQL 兼容模式，自动导入建表脚本和演示数据）。两种建表脚本均包含 48 张表。
- 客流采集包含幂等去重、弱网补传、设备心跳的处理逻辑；规则式客流洞察；可选高德 Web 服务（无 key 时使用内置坐标与估算逻辑）。
- 平台智能体默认使用本地规则/模板，也提供可选 OpenAI 兼容远程接口配置；本次仅验证了本地启动与相关管理接口，远程模型调用未联网实测。

### 管理后台（Vue 3 / Vite / Element Plus）

- 20 个路由页面（19 个业务页面 + 登录页），覆盖：仪表盘、客流监控、游客画像、景区资源、地图与定位、商户与农户、助农商品、订单交易、内容资源、AI 智能体、小程序运营、经营商品/订单/结算、JDBC 与异步请求教学演示、安全与存证、用户反馈、系统管理。
- 哈希路由，部署基础路径 `/admin/`，接口基础路径 `/api/v1`。
- 使用 Pinia 保存登录态，Vue Router 路由守卫结合权限目录控制菜单与页面访问。

### 微信小程序源码

- 原生微信小程序源码，16 个页面、5 个 tabBar 入口：首页、智能体、行程建议、路线与详情、景点与详情、农文旅资源/商品详情、我的/我的路线/收藏/反馈/公告、预约下单页面。
- 包含接口封装、离线缓存与弱网模拟、老年模式等页面逻辑；演示用户为固定 `USER_ID=1`，未接入真实微信登录。
- **本次未在微信开发者工具或真机上编译/运行小程序**；仅完成源码清点与静态检查。

### 明确的演示边界

- 区块链/存证、支付/退款、结算、JdbcDemo 回调超时事务回滚均为应用内演示或数据库状态流转，**不连接真实支付渠道、公链或银行系统**。
- 小程序“推送”为写入消息记录并估算触达，不调用真实微信订阅消息接口。
- 未进行高并发、安全渗透、灾备或生产部署验证；默认安全配置为了便于本地演示而放宽，详见下文。

## 目录结构

```text
.
├─ backend/                         Spring Boot 多模块后端（含 1 个 H2 集成测试类）
├─ admin-vue/                       Vue 3 管理端源码与 package-lock.json
├─ miniprogram/                     原生微信小程序源码（不含真实 appid）
├─ database/
│  ├─ schema.sql                    MySQL 8.0 建库建表脚本（含 DROP DATABASE，注意见下）
│  ├─ seed.sql                      合成演示数据
│  └─ patch_20261110_permissions.sql 旧库升级用权限增量补丁
├─ config/application.example.yml   Spring 外置配置模板（占位值，不自动加载）
├─ .env.example                     环境变量示例（占位值，不自动加载）
├─ .gitignore
├─ LICENSE                         MIT（Copyright 2026 Xiaoxie）
├─ THIRD_PARTY_NOTICES.md          第三方组件与许可说明
└─ README.md
```

## 环境要求

- **后端目标 JDK 17**；本次实际验证环境为 Eclipse Adoptium JDK 25.0.5.1 + Maven 3.10.3（构建配置对 JDK 23+ 启用了 Lombok 注解处理参数；JDK 17 未在本轮实跑）。
- **管理端**：Node.js 与 npm；本次使用 Node 26.15.1、npm 11.21.3。
- **数据库**：H2 档位无需安装；MySQL 档位需要 MySQL 8.0（未在本轮实测）。
- 微信开发者工具（可选，仅用于运行小程序；未在本轮实测）。

## 快速开始：H2 免安装本地演示

以下命令在 Windows PowerShell 中执行，工作目录为仓库根目录。

### 1. 构建管理端

```powershell
cd admin-vue
npm ci
npm run build
```

构建产物输出到仓库根目录的 `admin/`（由 `.gitignore` 忽略，不提交）。若 Windows 下临时目录权限导致 esbuild/打包失败，可指定仓库内临时目录后重试：

```powershell
New-Item -ItemType Directory -Force -Path ../.tmp | Out-Null
$env:TMP = (Resolve-Path ../.tmp).Path
$env:TEMP = $env:TMP
npm run build
```

### 2. 构建并启动后端（H2）

```powershell
cd ../backend
mvn -B -DskipTests package

$env:SPRING_PROFILES_ACTIVE = "h2"
$env:GLT_JWT_SECRET = -join (1..48 | ForEach-Object { '{0:x2}' -f (Get-Random -Maximum 256) })
$env:GLT_ADMIN_DIR = "../admin"
java -Dfile.encoding=UTF-8 -jar glt-api/target/glt-api.jar
```

启动后：

- 管理后台：<http://127.0.0.1:18080/admin/>
- 后端接口前缀：`http://127.0.0.1:18080/api/v1`
- H2 控制台（仅 h2 档位开启，仅限本地）：<http://127.0.0.1:18080/h2-console>，JDBC URL `jdbc:h2:mem:guilin`，用户名 `sa`，密码为空。

H2 档位每次启动会自动导入 `db/h2-schema.sql` 与合成演示数据，并将演示数据日期平移到启动当日附近，以保持近 7 天客流趋势可用。

### 3. 本地演示账号

以下账号仅用于本地合成演示数据（公开密码 `123456`）：

| 用户名 | 角色 | 说明 |
| --- | --- | --- |
| `admin_zhang` | 平台管理员 | 管理端全部权限，适合先看后台 |
| `reviewer_li` | 审核员 | 内容/商户/商品审核类权限 |
| `operator_chen` | 运营人员 | 运营类菜单 |
| `spot_yulonghe` | 景区管理员 | 本景区相关权限 |
| `merchant_yulonghe` | 商户 | 商品上下架、订单、结算 |
| `farmer_wei` | 农户 | 农户经营相关权限 |
| `wx_openid_li001` | 游客 | 仅小程序演示身份，无管理端权限 |

## MySQL 8.0 档位（本地开发）

> **注意：`database/schema.sql` 开头包含 `DROP DATABASE IF EXISTS guilin_smart_tourism;`。** 不要对已有同名业务库直接执行，也不要用于生产环境。

```powershell
# 在仓库根目录执行，按提示输入本机 MySQL 管理账号密码
mysql -u root -p < database/schema.sql
mysql -u root -p guilin_smart_tourism < database/seed.sql
```

`database/patch_20261110_permissions.sql` 仅用于升级旧版本数据库的权限增量补丁；全新初始化与 H2 演示无需执行。

启动前在 PowerShell 会话中注入连接与密钥环境变量：

```powershell
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:DB_USERNAME = "<your_mysql_user>"
$env:DB_PASSWORD = "<your_mysql_password>"
# 默认连接 127.0.0.1:3306/guilin_smart_tourism；如不同可设置 DB_URL（见 .env.example）
$env:DB_URL = "jdbc:mysql://127.0.0.1:3306/guilin_smart_tourism?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true"
$env:GLT_JWT_SECRET = -join (1..48 | ForEach-Object { '{0:x2}' -f (Get-Random -Maximum 256) })
$env:GLT_ADMIN_DIR = "../admin"
```

可在 `application.yml` 默认 `dev` 档位下启动 `mvn -B -DskipTests package` 产物。**MySQL 建库、数据导入及 `dev` 档位启动本轮未实测。**

## 配置模板与环境变量

- `.env.example` 与 `config/application.example.yml` 均为**占位模板，不会被程序自动加载**。请勿把真实凭据写入仓库；需要外置配置时，可将 `config/application.example.yml` 复制为 `config/application.yml`（已被 `.gitignore` 忽略）或使用环境变量。
- 关键变量：

| 变量 | 必填/默认 | 说明 |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | 默认 `dev` | `h2` 为内存库演示，`dev` 为 MySQL |
| `GLT_JWT_SECRET` | **必填，无默认值** | JWT HMAC 密钥，请使用不少于 32 字节随机值 |
| `GLT_ADMIN_DIR` | 默认 `../admin` | 管理端构建产物目录，相对启动后端时的工作目录 |
| `SERVER_PORT` | 默认 `18080` | 后端端口（仅通过外置配置模板示例） |
| `DB_USERNAME` / `DB_PASSWORD` | `dev` 档位必填，无默认值 | MySQL 账号密码 |
| `DB_URL` | 默认本机 `guilin_smart_tourism` | 如需自定义 MySQL 连接串 |
| `GLT_AMAP_KEY` / `GLT_AMAP_BASE_URL` | 默认空 / 高德官方地址 | 可选；未填 key 时 `/api/v1/map/status` 返回 `enabled:false` |
| `GLT_AGENT_LLM_PROVIDER` | 默认 `local` | 可选远程 OpenAI 兼容配置，涉及 `GLT_AGENT_LLM_BASE_URL`、`GLT_AGENT_LLM_MODEL`、`GLT_AGENT_API_KEY`；本轮未实测远程调用 |

## 测试与验证记录

以下为 2026-12-30 在 Windows/PowerShell 对整理后的仓库实际执行的结果。

### 1. 后端测试

```powershell
cd backend
mvn -B test
```

- 实际结果：`Tests run: 4, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS`，总耗时约 25.056s。
- 测试类：`backend/glt-api/src/test/java/com/guilin/tourism/api/TourismApplicationIntegrationTest.java`，使用 `@SpringBootTest` + `@AutoConfigureMockMvc` + `@ActiveProfiles("h2")`，测试内注入随机 JWT 密钥与临时管理端目录。
- 覆盖内容：H2 档位启动（含 48 张表与合成数据）；匿名访问 `/api/v1/mini/home` 返回 `banners`；管理员 `admin_zhang` 登录后访问 `/api/v1/auth/me`、`/api/v1/dashboard/overview`（含 `statDate`）、`/api/v1/jdbc/tables`（48 张表）；未认证访问 `/api/v1/dashboard/overview` 返回 401；未认证访问 `/pom.xml` 返回 401，带有效 token 访问 `/pom.xml`、`/application.yml`、`/application-dev.yml`、`/db/h2-schema.sql` 返回业务 JSON 错误信封 `code=404` 且不含文件内容。

### 2. 后端打包

```powershell
cd backend
mvn -B -DskipTests clean package
```

- 实际结果：6 个 Maven reactor 模块均为 `SUCCESS`（5 个子模块 + 父 POM），`BUILD SUCCESS`，总耗时 39.029s。
- 说明：本次实际使用 JDK 25.0.5.1，根 POM 中 `lombok.version=1.18.42`，并在 JDK 23+ 自动启用的 `jdk23-annotation-processing` profile 中追加 `-proc:full`；编译目标仍为 Java 17。JDK 17 环境未实跑。

### 3. 管理端安装与构建

```powershell
cd admin-vue
npm ci --no-audit --no-fund
npm run build
```

- `npm ci`：`added 86 packages in 46s`。
- `npm run build`（Vite 6.4.6）：`1721 modules transformed`，构建耗时 15.04s，输出到 `admin/` 共 44 个文件、1,725,043 字节。
- 存在一个非致命警告：`index-C99CdHCc.js` 约 1,128.16 kB，超过 500 kB 建议值；未做代码分割优化。构建产物已从发布源码中排除。

### 4. H2 启动与接口/页面冒烟

- 启动命令核心参数：`SPRING_PROFILES_ACTIVE=h2`、随机 48 字节 `GLT_JWT_SECRET`、`GLT_ADMIN_DIR=../admin`、`--server.port=18081`（为冒烟临时改端口）。
- 日志：`Started TourismApplication in 14.518 seconds`；`DemoDataRefresher` 输出演示数据日期平移 99 天、共 12,366 行，7 天客流趋势保持完整。
- `/admin/`：HTTP 200，页面标题「桂林智慧旅游服务平台 · 管理后台」；`/admin/assets/index-C99CdHCc.js`：HTTP 200，1,128,156 字节。
- `POST /api/v1/auth/login`（`admin_zhang` / `123456`）：HTTP 200，`code=200`，角色 `PLATFORM_ADMIN`，权限数 16。
- 带 token：`/api/v1/auth/me`、`/api/v1/dashboard/overview`、`/api/v1/dashboard/insights` 均 `code=200`；`/api/v1/jdbc/tables` 返回 48 张表；`/api/v1/map/status` 返回 `code=200` 且 `enabled=false`（未配置高德 key）。
- 未带 token：`/api/v1/dashboard/overview` 返回 HTTP 401；`/api/v1/mini/home` 可匿名访问并返回 `code=200`。
- 静态敏感路径检查：带有效 token 请求 `/pom.xml`、`/application.yml` 时，HTTP 状态为 200，但响应体是统一业务错误 JSON（`{"code":404,"message":"请求的资源不存在",...}`），不返回配置文件内容；未认证请求返回 401。客户端判断成功与否需以 JSON `code` 为准。

### 本轮未验证的范围

- 未在 MySQL 8.0 实例执行 `schema.sql` / `seed.sql`，也未启动 `dev` 档位验证 JDBC 真实 MySQL 行为（仅验证了 H2 的 MySQL 兼容模式）。
- 未在 JDK 17 上单独跑构建与测试（仅在 JDK 25 上验证，编译目标为 17）。
- 未在微信开发者工具或真机上编译、预览或测试小程序；未接入真实微信登录、支付、订阅消息。
- 未使用真实高德 key 调用在线地图/地理编码服务；未调用远程 OpenAI 兼容大模型。
- 未验证生产安全性、性能/并发、容量、备份恢复、HTTPS 反向代理等。

## 安全与部署提醒

本项目为了本地演示保留了若干**非生产**设置，公开部署前必须重新评估和加固：

- `h2` 档位开启 `/h2-console`，且使用固定内存库与 `sa` 空密码；禁止用于公网或生产。
- 安全配置允许跨域来源通配（`allowedOriginPatterns("*")`、常见方法与全部请求头），关闭 CSRF，采用无状态 JWT；应按实际前后端域名收紧 CORS 并评估其他防护。
- `/api/v1/traffic/collect` 设备采集接口当前匿名开放，源码注释标明设备密钥为占位；正式使用前应接入真实设备认证/签名与限流。
- `/api/v1/mini/**` 等小程序接口有匿名开放范围；小程序以固定 `USER_ID` 演示，不是真实微信登录鉴权。
- `/admin/**` 仅映射管理端构建后的静态前端资源；后台业务接口仍要求 JWT 与权限点校验。
- 演示账号与密码公开，仅用于本地合成数据；不要导入真实用户数据，也不要将此演示凭据用于任何公网服务。
- 数据库脚本中的 `schema.sql` 会删除并重建同名库；执行前确认目标实例与备份。
- 仓库与运行日志中不应提交真实密钥、数据库密码、地图/LLM API Key、设备凭据或真实用户个人信息。

## 小程序本地运行提示

1. 使用微信开发者工具导入 `miniprogram/` 目录（无 npm 构建步骤）。
2. 将 `miniprogram/project.config.json` 的 `appid`（当前为占位 `touristappid`）替换为自有小程序 AppID。
3. 在 `miniprogram/config.js` 中选择环境并修改接口地址：`devtools` 默认 `http://127.0.0.1:18080/api/v1`；真机调试需把占位 `LAN_IP=192.168.1.100` 改为运行后端的电脑局域网 IP；正式环境需使用自有 HTTPS 域名并配置合法域名。
4. 本地调试需按 `config.js` 注释在开发者工具中设置“不校验合法域名”；当前 `USER_ID=1` 为合成演游客身份，接入生产前需替换为真实登录态。

## 许可证与第三方组件

- 项目自有源码与文档采用 [MIT License](LICENSE)，Copyright 2026 Xiaoxie。
- 后端 Maven 依赖、管理端 npm 依赖及微信小程序运行环境涉及第三方组件，名称、锁定版本与许可证说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。本仓库未附带任何第三方源码、JAR、npm 依赖目录或媒体素材；构建时会从公共仓库按声明下载依赖，请自行遵守其许可。
- 如发现仓库中仍含不应公开的敏感信息或第三方内容，请停止二次分发并联系维护者清理。
