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

在 MySQL 中创建 `smart_agri` 数据库，并为项目账号授予该库所需权限。模块二的健康检查只执行 `SELECT 1`。在 PowerShell 中配置本机账号后启动。

```powershell
$env:DB_USERNAME = '你的数据库账号'
$env:DB_PASSWORD = '你的数据库密码'
$env:SPRING_PROFILES_ACTIVE = 'mysql'
mvn -f '后端/pom.xml' spring-boot:run
```

默认连接 `localhost:3306/smart_agri`。可通过 `DB_URL` 指定其他连接地址，通过 `SERVER_PORT` 覆盖默认的 8080 端口。账号和密码由环境变量提供。

## 前后端联调

前端开发服务器把 `/api` 原样代理到 `http://localhost:8080`，可用 `GET /api/health` 验证转发。浏览器直接访问后端时，CORS 默认允许 `http://localhost:5173` 和 `http://127.0.0.1:5173`。如需其他来源，通过 `APP_CORS_ALLOWED_ORIGINS` 设置逗号分隔的完整来源地址。

`/api/health` 是模块二工程检测接口。模块三的业务接口以 [模块一 OpenAPI 契约](doc/智慧农业综合管理平台_模块一接口契约.openapi.json) 为准。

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
