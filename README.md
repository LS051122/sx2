# 智慧农业综合管理平台

第五组前后端协同开发实训项目。

## 项目目录

| 目录 | 内容 |
| --- | --- |
| `frontend/` | Vue 3 / Vite 前端工程 |
| `backend/` | Spring Boot 后端工程 |
| `doc/` | 需求与接口契约、工程化协作规范及验收记录 |

## 功能入口

启动前后端后，打开 `http://localhost:5173` 登录。访客可直接打开 `/trace` 查询已发布的溯源。

| 菜单 | 功能 |
| --- | --- |
| 运营概览 | 授权地块统计、环境趋势、农事进度、可视化大屏 |
| 设备与环境 | 地块、设备档案、最新与历史指标、远程启停、安全锁、命令记录、告警处置、阈值和 XLSX 环境报表 |
| 农业生产 | 工单派发与打卡、农资库存和流水、采收登记、溯源发布和二维码 |
| 系统管理 | 用户、角色权限、操作日志及个人改密 |

## 启动前端

在仓库根目录执行以下命令，前端默认运行在 `http://localhost:5173`。

```powershell
npm --prefix frontend ci
npm --prefix frontend run dev
```

## 启动后端

后端使用 JDK 17、Maven 3.8+、Spring Boot 3、MyBatis-Plus 和 MySQL 8.0。

在仓库根目录执行以下命令。先用 `mvn -v` 确认 Maven 使用的是 JDK 17。

```powershell
mvn -f 'backend/pom.xml' spring-boot:run
```

默认启用 `local` 配置，以 H2 内存数据库验证后端能独立启动。访问 `http://localhost:8080/api/health`，数据库可连接时 HTTP 状态为 200，响应示例如下。

```json
{"code":200,"message":"success","data":{"status":"UP"}}
```

应用运行但数据库不可用时，健康检查返回 HTTP 503 和 `{"code":503,"message":"数据库暂不可用","data":null}`。

## 连接 MySQL 8.0

在 MySQL 中创建使用 `utf8mb4` 的 `smart_agri` 数据库。新库按顺序执行 [基础与农业业务 SQL](backend/src/main/resources/db/module3.sql) 和 [设备、告警与报表 SQL](backend/src/main/resources/db/iot.sql)，或在具有建表权限的初始化会话中设置 `DB_INIT_MODE=always` 并启动一次。初始化后恢复默认的 `never`，以保留后续调整的角色授权。

已部署模块三且已有数据的库，升级时在原库执行一次 `iot.sql`，再启用新后端。若同库已有来自独立设备实现的 `device` 表，先核对新脚本中的表结构，再按实际结构迁移设备数据。

```powershell
$env:DB_USERNAME = '你的数据库账号'
$env:DB_PASSWORD = '你的数据库密码'
$env:SPRING_PROFILES_ACTIVE = 'mysql'
mvn -f 'backend/pom.xml' spring-boot:run
```

默认连接 `localhost:3306/smart_agri`。可通过 `DB_URL` 指定其他连接地址，通过 `SERVER_PORT` 覆盖默认的 8080 端口。账号和密码由环境变量提供。

## 前后端联调

前端开发服务器把 `/api` 原样代理到 `http://localhost:8080`，可用 `GET /api/health` 验证转发。浏览器直接访问后端时，CORS 默认允许 `http://localhost:5173` 和 `http://127.0.0.1:5173`。如需其他来源，通过 `APP_CORS_ALLOWED_ORIGINS` 设置逗号分隔的完整来源地址。

`/api/health` 是工程检测接口。管理端和公开业务接口以 [模块一 OpenAPI 契约](doc/智慧农业综合管理平台_模块一接口契约.openapi.json) 为准。

## 模块三 账号和农业业务

首次初始化时，在启动服务的 PowerShell 中配置管理员账号和密码。只有用户表为空时才会创建账号。

```powershell
$env:APP_ADMIN_USERNAME = 'admin'
$env:APP_ADMIN_PASSWORD = Read-Host '设置初始管理员密码（8 至 64 字符）' -MaskInput
mvn -f 'backend/pom.xml' spring-boot:run
```

本地模式使用内存数据库，重启后需要重新初始化。MySQL 模式保存账号和业务数据。部署时可为 `APP_JWT_SECRET` 提供随机生成的长密钥（至少 32 字节），使各应用实例能验证同一套会话。缺省时使用进程内临时密钥，应用重启后需要重新登录。

1. 调用 `GET /api/auth/captcha`，将 `imageBase64` 按 PNG 显示或保存。验证码有效期 120 秒且只能使用一次。
2. 向 `POST /api/auth/login` 提交 `username`、`password`、`captchaId` 和 `captchaCode`。业务请求携带 `Authorization: Bearer <token>`。
3. 管理员通过 `/api/users` 创建农户，通过 `/api/plots` 建立其负责的地块，再创建和派发 `/api/farm-tasks` 工单。被指派的农户登录后开始工单并提交完成结果。
4. 农资出入库需要 UUID 格式的 `requestId`，相同内容重试复用原流水。采收和溯源可在农事工单完成后验证。公开溯源使用发布时的快照，撤下后返回 404。

内置角色 ID 为 1 管理员、2 运维、3 农户、4 监管。非管理员按地块归属和显式授权读取业务数据。角色权限码由 `GET /api/permissions` 提供。

工时按 0.1 小时填报，且不得超过从开始打卡到提交完成的实际时长。

溯源可关联同地块设备。发布时将采收当日的有效环境样本汇总到公开快照，已发布档案提供溯源链接和可下载二维码。

可将 [模块三自测集合](doc/module3.postman_collection.json) 导入 Postman，默认指向本机 8080 端口。每次登录前重新获取验证码，并在本地环境变量填入对应账号的密码。手动验收工单时，完成请求中的 0.1 小时需实际经过至少 6 分钟。原阶段的结果见 [模块三后端接口自测记录](doc/module3-backend-verification.md)。

## 设备联调

本地演示可在启动后端前设置 `$env:APP_IOT_SIMULATOR = 'true'`。先创建农户和地块，再在设备档案中建一个编码为 `SIM-SENSOR-01` 的温湿度传感器和一个编码为 `SIM-PUMP-01` 的水泵。模拟器给 `SIM-` 设备每 60 秒上报心跳和已配置的指标，并对已领取的启停命令返回模拟回执。为地块配置低于模拟温度 24 °C 的上限，可联调监测、告警和环境报表。

网关接入时，后端的 `APP_IOT_GATEWAY_TOKEN` 通过环境变量配置，调用方通过 `X-Gateway-Token` 传入。应用网关接口如下。

| 方法与路径 | 请求与效果 |
| --- | --- |
| `POST /api/gateway/devices/{code}/telemetry` | `runStatus` 为运行状态，`readings` 数组包含 `metricCode`、`value`、`collectedAt` 和 `valid`。空数组可仅上报心跳。 |
| `POST /api/gateway/devices/{code}/commands/claim` | 领取命令，每项返回 `id`、`action` 和 `requestId`。 |
| `POST /api/gateway/devices/{code}/commands/{id}/receipt` | 提交 `success`，失败时可附带 `reason`。 |

180 秒无心跳判定离线。命令受理后最多等待 30 秒回执，超时需要现场核对。报表和趋势只统计有效样本，时间范围左闭右开，最多 31 天。趋势按上海时间整点分组。单园区部署中，授权范围内有地块时园区数为 1。

## 构建与目录

```powershell
mvn -f 'backend/pom.xml' verify
npm --prefix frontend ci
npm --prefix frontend run build
java -jar 'backend/target/smart-agri-backend-0.1.0-SNAPSHOT.jar'
```

部署前端时，将 `frontend/dist` 发布到静态站点，将 `/api/*` 转发到后端，并将其他前端路由回退到 `index.html`，使管理页和扫码链接可以直接打开。

## 验收结果

| 环境 | 结果 |
| --- | --- |
| H2、Maven `verify` | 9 项通过，后端打包成功。覆盖权限、生产与溯源、采集去重、告警闭环、批量受理、命令回执与超时、有效样本统计和 XLSX 内容。 |
| 独立 MySQL 8.0.46 | 新建数据库初始化成功，同一套 9 项接口测试通过。 |
| Edge、前后端联调 | 验证登录、设备建档、环境监测、模拟启停、告警处置、XLSX 下载、地块点位、二维码及游客公开溯源。 |

Java 源码位于 `backend/src/main/java/com/agri`。

| 目录 | 职责 |
| --- | --- |
| `controller` | HTTP 接口和状态码 |
| `service` | 业务逻辑 |
| `mapper` | MyBatis-Plus 数据访问 |
| `common` | 通用响应结构 |
| `config` | Web 和跨域配置 |

应用配置位于 `backend/src/main/resources`，自动检查位于 `backend/src/test/java`。

开发约定见 [模块二工程化与版本协作规范](doc/模块二-工程化与版本协作规范.md) 和 [后端分支协作说明](doc/module2-git-workflow.md)。
