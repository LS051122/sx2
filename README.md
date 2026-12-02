# 智慧农业综合管理平台

第五组前后端协同开发实训项目。

## 项目目录

| 目录 | 内容 |
| --- | --- |
| `frontend/` | Vue 3 / Vite 前端工程 |
| `后端/` | Spring Boot 后端工程 |
| `doc/` | 模块一需求与接口契约、模块二工程化与协作规范 |

## 启动前端

在仓库根目录执行以下命令，前端默认运行在 `http://localhost:5173`。

```powershell
npm --prefix frontend ci
npm --prefix frontend run dev
```

## 启动后端

模块二后端使用 JDK 17、Maven 3.8+、Spring Boot 3、MyBatis-Plus 和 MySQL 8.0。

在仓库根目录执行以下命令。先用 `mvn -v` 确认 Maven 使用的是 JDK 17。

```powershell
mvn -f '后端/pom.xml' spring-boot:run
```

默认启用 `local` 配置，以 H2 内存数据库验证后端能独立启动。访问 `http://localhost:8080/api/health`，数据库可连接时 HTTP 状态为 200，响应示例如下。

```json
{"code":200,"message":"success","data":{"status":"UP"}}
```

应用运行但数据库不可用时，健康检查返回 HTTP 503 和 `{"code":503,"message":"数据库暂不可用","data":null}`。

## 连接 MySQL 8.0

在 MySQL 中创建使用 `utf8mb4` 的 `smart_agri` 数据库。首次启动模块三时，在目标数据库执行 [建表与初始化脚本](后端/src/main/resources/db/module3.sql)，或在具有建表权限的初始化会话中设置 `DB_INIT_MODE=always` 并启动一次。初始化后恢复默认的 `never`，避免重新写入初始角色授权。配置本机数据库账号后启动。

```powershell
$env:DB_USERNAME = '你的数据库账号'
$env:DB_PASSWORD = '你的数据库密码'
$env:SPRING_PROFILES_ACTIVE = 'mysql'
mvn -f '后端/pom.xml' spring-boot:run
```

默认连接 `localhost:3306/smart_agri`。可通过 `DB_URL` 指定其他连接地址，通过 `SERVER_PORT` 覆盖默认的 8080 端口。账号和密码由环境变量提供。

## 前后端联调

前端开发服务器把 `/api` 原样代理到 `http://localhost:8080`，可用 `GET /api/health` 验证转发。浏览器直接访问后端时，CORS 默认允许 `http://localhost:5173` 和 `http://127.0.0.1:5173`。如需其他来源，通过 `APP_CORS_ALLOWED_ORIGINS` 设置逗号分隔的完整来源地址。

`/api/health` 是工程检测接口。模块三业务接口以 [模块一 OpenAPI 契约](doc/智慧农业综合管理平台_模块一接口契约.openapi.json) 为准。

## 模块三 账号和农业业务

首次初始化时，在启动服务的 PowerShell 中配置管理员账号和密码。只有用户表为空时才会创建账号。

```powershell
$env:APP_ADMIN_USERNAME = 'admin'
$env:APP_ADMIN_PASSWORD = Read-Host '设置初始管理员密码（8 至 64 字符）' -MaskInput
mvn -f '后端/pom.xml' spring-boot:run
```

本地模式使用内存数据库，重启后需要重新初始化。MySQL 模式保存账号和业务数据。部署时可为 `APP_JWT_SECRET` 提供随机生成的长密钥（至少 32 字节），使各应用实例能验证同一套会话。缺省时使用进程内临时密钥，应用重启后需要重新登录。

1. 调用 `GET /api/auth/captcha`，将 `imageBase64` 按 PNG 显示或保存。验证码有效期 120 秒且只能使用一次。
2. 向 `POST /api/auth/login` 提交 `username`、`password`、`captchaId` 和 `captchaCode`。业务请求携带 `Authorization: Bearer <token>`。
3. 管理员通过 `/api/users` 创建农户，通过 `/api/plots` 建立其负责的地块，再创建和派发 `/api/farm-tasks` 工单。被指派的农户登录后开始工单并提交完成结果。
4. 农资出入库需要 UUID 格式的 `requestId`，相同内容重试复用原流水。采收和溯源可在农事工单完成后验证。公开溯源使用发布时的快照，撤下后返回 404。

内置角色 ID 为 1 管理员、2 运维、3 农户、4 监管。非管理员按地块归属和显式授权读取业务数据。角色权限码由 `GET /api/permissions` 提供。

工时按 0.1 小时填报，且不得超过从开始打卡到提交完成的实际时长。

溯源关联设备通过设备数据适配器核对 `device.id`、`device.plot_id`。3 号的物联网数据表接入前，溯源可用空的 `deviceIds` 验证发布流程。

运行 `mvn -f '后端/pom.xml' verify` 可复核后端接口测试，结果见 [模块三后端接口自测记录](doc/module3-backend-verification.md)。可将 [模块三自测集合](doc/module3.postman_collection.json) 导入 Postman，默认指向本机 8080 端口。每次登录前重新获取验证码，并在本地环境变量填入对应账号的密码。手动验收工单时，完成请求中的 0.1 小时需实际经过至少 6 分钟。

## 构建与目录

```powershell
mvn -f '后端/pom.xml' verify
java -jar '后端/target/smart-agri-backend-0.1.0-SNAPSHOT.jar'
```

Java 源码位于 `后端/src/main/java/com/agri`。

| 目录 | 职责 |
| --- | --- |
| `controller` | HTTP 接口和状态码 |
| `service` | 业务逻辑 |
| `mapper` | MyBatis-Plus 数据访问 |
| `common` | 通用响应结构 |
| `config` | Web 和跨域配置 |

应用配置位于 `后端/src/main/resources`，自动检查位于 `后端/src/test/java`。

开发约定见 [模块二工程化与版本协作规范](doc/模块二-工程化与版本协作规范.md) 和 [后端分支协作说明](doc/module2-git-workflow.md)。
