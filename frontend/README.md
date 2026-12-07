# CountDiary · Frontend

面向大学生的日常记账与 AI 消费复盘前端。当前已包含可直接使用的看板页面，默认连接本地 Spring Boot 后端，覆盖记账、预算、固定支出、统计图表和 AI 对话；浏览器内 Mock 后端可按需开启。

## 技术栈

Vue 3 (`<script setup lang="ts">`) · Vite · TypeScript · Pinia · Vue Router · Element Plus · ECharts · Axios

## 启动

```sh
npm install
npm run dev      # http://localhost:5173
npm run build    # vue-tsc 类型检查 + 生产构建
```

开发服务器已配置代理：`/api` → `http://localhost:8080`，联调真实后端时无需改前端代码。

后端需在**仓库根目录**启动，默认数据库为 `./student_ledger.db`；若从其他目录启动，用 `DB_PATH` 指定绝对路径，避免新建空库：

```sh
java -DDB_PATH=C:/path/to/CountDiary/student_ledger.db -jar backend/target/*.jar
```

`student_ledger.db` 已在 `.gitignore` 中，只保存在本机，不入库。首次启动会自动建表、写入 13 个内置分类，并创建默认管理员 `admin` / `123456`。

演示账号：本机演示库（若已存在）为 `Rainan` / `Password123`；全新环境请用 `admin` / `123456` 登录后在管理后台建号。

## 页面

- **看板**：月度收支 KPI、每日支出趋势、预算执行与预警、分类消耗环形图、消费日历、近 6 个月对比、账单流水、固定支出模板。
- **账单**：按月份、收支类型、分类、备注筛选；新增 / 编辑 / 删除；导出 Excel。
- **AI 助手**：抽屉式对话，支持一句话记账、查本月花销、问预算、查最近账单；记账成功后自动静默刷新看板。
- **月度诊断**：生成 Markdown 消费诊断报告（健康度、分类 Top 5、消费节奏、行动建议）。
- **登录 / 注册**：Mock 下真实走注册、登录与 JWT 存储流程。

## 目录约定

```
src/
├── types/       # docs/API.md 全量 DTO / VO 类型
├── api/         # axios 封装与按模块接口（auth/categories/records/budgets/templates/analytics/ai）
├── mock/        # 浏览器内 Mock 后端：路由、鉴权、持久化、SSE、xlsx 导出
├── stores/      # Pinia 账本状态（月份、看板、账单、模板）
├── components/  # 图表、账单表格、预算、AI 抽屉等
├── views/       # DashboardView / LoginView
├── router/      # 路由与登录守卫
└── utils/       # token、日期、金额格式化、Markdown 渲染
```

## Mock 模式

- **默认关闭**：`.env` 中已配置 `VITE_USE_MOCK=false`，所有 `/api` 请求经 Vite 代理转发到真实后端。
- 无后端演示时，在 `.env.local` 中设置 `VITE_USE_MOCK=true` 并重启 dev server；数据保存在 `localStorage`（key `student_ledger:mock-db:v1`），跨刷新保留，跨月自动重新播种。
- Mock 数据覆盖最近 6 个月、约 340 笔校园消费流水、月度预算与固定支出模板；AI 对话逐字流式返回，记账后发送 `action_refresh`。
- 重置演示数据：浏览器控制台执行 `localStorage.removeItem('student_ledger:mock-db:v1')` 后刷新。

## 使用示例

```ts
import { recordApi, budgetApi, aiApi } from '@/api'

const page = await recordApi.list({ page: 1, size: 10 })
await budgetApi.set({ targetMonth: '2026-11', amount: 1500 })

let answer = ''
await aiApi.chat(
  { conversationId: aiApi.createConversationId(), message: '中午食堂牛肉面16.5元' },
  {
    onText: (chunk) => { answer += chunk },
    onRefresh: () => { /* 静默刷新账单与看板 */ },
  },
)
```

错误提示与 401 跳转由 `App.vue` 注入 Element Plus 消息与路由；请求层默认会清理 token 并跳转 `/login`。
