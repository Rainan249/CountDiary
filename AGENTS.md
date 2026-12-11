# Project: CountDiary (学生日常记账与 AI 复盘系统)

## 1. Workspace Structure
- `docs/schema.sql`: 数据库建表与初始化分类脚本（唯一数据模型标准，MySQL 8.0 兼容；默认运行的 SQLite 脚本位于 `backend/src/main/resources/db/schema-sqlite.sql` 与 `data-sqlite.sql`）。
- `docs/API.md`: 前后端 RESTful 接口与 Spring AI Tool 契约（唯一接口标准）。
- `backend/`: Spring Boot 3 后端工程（端口 `8080`，基础路径 `/api/v1`）。必须在仓库根目录启动，默认数据库为 `./student_ledger.db`；从其他目录启动时用 `DB_PATH` 指定路径（如 `-DDB_PATH=C:/path/to/student_ledger.db`），严禁在不同目录生成空库。
- `frontend/`: Vue 3 前端工程（端口 `5173`，通过 Vite Proxy 转发 `/api` 至 `8080`）。

## 2. Core Engineering Rules (Strict)
1. **Contract-First（契约优先）**：编写任何 Controller、DTO、SQL 或前端 API 请求前，必须先读取 `docs/API.md` 和 `docs/schema.sql`。严禁擅自更改字段名（如 `recordDate`、`categoryId`）或状态码约定。
2. **Data Isolation（多用户隔离）**：所有业务表（除 `sys_user`、`biz_category` 外）均强绑定 `user_id`。后端必须通过拦截器解析 JWT 存入 `UserContext` 获取当前用户，严禁信任前端传入的 `userId`。
3. **Financial Precision（财务精度）**：后端金额统一使用 `BigDecimal`（对应 `DECIMAL(10,2)`），严禁使用 `Double`/`Float`；统计口径严格按实际消费日期 `record_date` 归属自然月。
4. **Vertical Slice Delivery（垂直切片推进）**：按业务模块逐个交付（数据库 -> 后端 Service/Controller -> 前端页面联调），避免一次性生成大量未验证文件。

## 3. Backend Conventions (`backend/`)
- **Tech Stack**: Java 17+, Spring Boot 3.x, MyBatis-Plus, SQLite（默认运行库）/ MySQL 8, Spring AI, JWT, EasyExcel.
- **Package Layout**: `com.rainan.ledger.{config, common, interceptor, entity, dto, vo, mapper, service, controller, ai}`.
- **Response Wrapper**: 所有非流式接口统一返回 `Result<T>`（`code: 200`, `message`, `data`），异常由 `@RestControllerAdvice` 全局捕获。
- **Spring AI**:
    - 聊天接口 `/ai/chat` 返回 `Flux<String>`（SSE 流式）。
    - 注册的 `@Tool` 方法内部直接从 `UserContext` 读取 `userId`；自然语言记账必须严格映射至 `biz_category` 内置的 13 项分类，信息缺失时主动追问。

## 4. Frontend Conventions (`frontend/`)
- **Tech Stack**: Vue 3 (`<script setup lang="ts">`), Vite, TypeScript, Pinia, Vue Router, Axios, Element Plus, ECharts.
- **Directory Layout**: `src/{api, stores, router, types, views, components, utils}`.
- **Code Style**:
    - 统一在 `src/api/` 下按模块封装请求，Axios 拦截器自动注入 `Authorization: Bearer <token>` 并统一处理 `401` 跳转登录与错误提示。
    - 图表组件（环形图、折线图、柱状图、日历热力图）需封装响应式 `resize` 监听与空数据占位状态。
    - **Mock 开关**：默认关闭（`.env` 中 `VITE_USE_MOCK=false`），请求统一经 Vite 代理走真实后端；仅无后端演示时设 `VITE_USE_MOCK=true`。