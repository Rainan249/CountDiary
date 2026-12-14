# CountDiary（学生日常记账与 AI 复盘系统）

面向大学生的日常记账、预算管理与 AI 消费复盘系统。采用前后端分离架构，默认使用嵌入式 **SQLite** 数据库实现零配置启动，同时也提供完整的 **MySQL 8.0** 兼容建表脚本。

## 核心功能

- **账单流水与看板**：月度收支 KPI、每日支出趋势、分类环形图、消费日历热力图、近 6 个月收支对比、多条件筛选与 Excel 导出。
- **预算管理**：月度总预算设置、执行进度预警，支持基于历史消费的 AI 预算建议。
- **小金库（多心愿目标）**：支持创建多个心愿储蓄目标，支持存入、支取与月末结余一键转入（幂等防重）。
- **周期性固定支出模板**：支持校园网、话费等固定扣款日模板，支持手动触发与定时自动入账。
- **AI 助手与月度诊断**：
  - 基于 Spring AI Tool Calling 的 SSE 流式对话，支持自然语言记账、查本月花销、查预算与最近账单。
  - 一键生成 Markdown 格式月度消费诊断报告。
  - 支持用户自带 API Key（BYOK）或选用管理员配置的全站默认 AI 模型。
- **管理控制台**：用户管理（启用/禁用、角色与密码重置）、全站默认 AI 配置与统计概览。

## 技术栈

- **后端 (`backend/`)**：Java 17+、Spring Boot 3.5、MyBatis-Plus、SQLite（默认）/ MySQL 8.0、Spring AI (OpenAI 兼容)、JWT、EasyExcel
- **前端 (`frontend/`)**：Vue 3 (`<script setup lang="ts">`)、Vite、TypeScript、Pinia、Vue Router、Element Plus、ECharts、Axios

## 目录结构

```text
CountDiary/
├── backend/                  # Spring Boot 3 后端工程（端口 8080，基础路径 /api/v1）
│   ├── Dockerfile            # 后端容器镜像构建文件
│   └── src/main/resources/db # SQLite 运行时建表与初始化分类脚本
├── frontend/                 # Vue 3 前端工程（端口 5173）
├── docs/
│   ├── API.md                # RESTful 接口与 Spring AI Tool 契约
│   └── schema.sql            # 数据模型标准（MySQL 8.0 兼容版）
└── AGENTS.md                 # 工程规范与开发约定
```

## 快速启动

### 1. 启动后端

必须在**仓库根目录**启动，默认会在当前目录读取或创建 `./student_ledger.db`（首次启动自动建表、写入 13 项内置分类并创建默认管理员）：

```sh
cd CountDiary
mvn -f backend/pom.xml spring-boot:run
```

或先打包再运行（在其他目录启动时请通过 `DB_PATH` 指定数据库绝对路径）：

```sh
mvn -f backend/pom.xml -DskipTests package
java -DDB_PATH=/path/to/student_ledger.db -DJWT_SECRET=your-random-secret-key-at-least-32-bytes -jar backend/target/student-ledger-backend-0.0.1-SNAPSHOT.jar
```

### 2. 启动前端

```sh
cd frontend
npm install
npm run dev      # 访问 http://localhost:5173
```

前端开发服务器已将 `/api` 代理至 `http://localhost:8080`；若仅需无后端纯前端演示，可在 `frontend/.env.local` 中设置 `VITE_USE_MOCK=true` 后重启。

### 3. 默认账号与上线提示

- **默认管理员**：`admin` / `123456`（由 `DefaultAdminInitializer` 在首次启动时创建，部署上线后请立即登录修改密码）。
- **生产环境变量**：务必通过 `JWT_SECRET` 注入至少 32 字节的随机密钥，不要使用开发默认值。
- **Docker 部署**：后端可直接基于 [backend/Dockerfile](backend/Dockerfile) 构建镜像，挂载 `/data` 目录持久化 SQLite 数据库；前端执行 `npm run build` 生成 `frontend/dist` 后交由 Nginx 托管并反代 `/api`（注意对 `/api/v1/ai/chat` 关闭 `proxy_buffering` 以支持 SSE 流式输出）。

## 测试与构建

```sh
# 后端单元测试（46 个用例）
mvn -f backend/pom.xml test

# 前端类型检查与生产构建
cd frontend && npm run build
```
