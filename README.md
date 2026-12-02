# 智慧农业综合管理平台

第五组前后端协同开发实训项目。

## 当前进度

- 模块一已归档需求规格说明书和 OpenAPI 接口契约。
- 模块二已初始化 Vue 3 / Vite 前端工程，并确定端口、代理和 Git 协作规范。
- 模块三已完成 P0 业务接口、MySQL 迁移和 Apifox 自测。登录、验证码和 JWT 接入由模块五完成。

## 目录说明

```text
doc/       实训文档、接口契约和 Apifox 自测
frontend/  Vue 3 + Vite 前端工程
backend/   Spring Boot、MyBatis-Plus 和 MySQL 迁移
```

## 后端本地启动

使用 JDK 17、Maven 3.8+ 和 MySQL 8.0。先创建独立演示库 `smart_agri_demo`，为本地数据库账号授予对该库的读写及迁移权限，包括创建阈值检查触发器。Flyway 在首次启动时建表并生成演示数据。

```powershell
$env:AGRI_DB_URL = 'jdbc:mysql://localhost:3306/smart_agri_demo?connectionTimeZone=UTC&preserveInstants=true'
$env:AGRI_DB_USER = 'smart_agri'
$env:AGRI_DB_PASSWORD = '<本地数据库账号的密码>'
cd backend
mvn spring-boot:run '-Dspring-boot.run.profiles=module3-demo'
```

后端监听 `127.0.0.1:8080`。演示模式下，从本机请求 `/api/plots` 可直接查看地块分页。需要验证运维或农户的地块权限时，可参考接口自测记录中的身份配置。

## 前端启动

```bash
cd frontend
npm install
npm run dev
```

前端开发服务器是 `http://localhost:5173`，也保留局域网监听。`/api` 请求通过 IPv4 回环地址代理至 `http://localhost:8080`。演示配置根据代理转发的来源地址限制接口为本机访问。

- [模块二工程化与版本协作规范](doc/模块二-工程化与版本协作规范.md)
- [后端分支协作说明](doc/module2-git-workflow.md)
- [模块三数据库设计与接口实现](doc/模块三-数据库设计与接口实现.md)
- [模块三 Apifox 接口自测记录](doc/模块三-Apifox接口自测记录.md)
