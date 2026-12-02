# 智慧农业综合管理平台

第五组前后端协同开发实训项目。

## 当前进度

- 模块一：需求规格说明书和 OpenAPI 接口契约已归档在 `doc/`。
- 模块二：已初始化 Vue 3 / Vite 前端工程，统一前端端口、接口代理和 Git 协作规范。
- 后端工程：由 1 号成员按接口契约建立 Spring Boot 工程，并监听 `8080` 端口。

## 目录说明

```text
doc/       模块文档、接口契约和协作规范
frontend/  Vue 3 + Vite 前端工程
```

## 前端启动

```bash
cd frontend
npm install
npm run dev
```

前端开发服务器固定为 `http://localhost:5173`，所有以 `/api` 开头的请求会被代理至 `http://localhost:8080`。

详细约定见 [模块二工程化与版本协作规范](doc/模块二-工程化与版本协作规范.md)。
