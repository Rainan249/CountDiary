# API 契约文档 (`docs/API.md`)

> 本文档为 `student-ledger` 前后端开发与 AI 编码代理的**唯一接口契约标准**。所有 DTO、VO、Controller 路径及前端 Axios 请求必须严格遵守本文档的字段命名与类型定义。

---

## 0. 全局约定

### 0.1 基础配置
- **Base URL**: `/api/v1`
- **数据格式**: `application/json; charset=UTF-8`（文件导出与 SSE 流式接口除外）
- **日期格式**:
  - 日期 (`DATE`): `YYYY-MM-DD`（如 `"2026-11-22"`）
  - 月份 (`MONTH`): `YYYY-MM`（如 `"2026-11"`）
  - 日期时间 (`DATETIME`): `YYYY-MM-DD HH:mm:ss`（如 `"2026-11-22 20:30:00"`）
- **金额精度**: JSON 中统一为保留 2 位小数的数字（后端对应 `BigDecimal`），如 `16.50`。

### 0.2 鉴权规则
- **免鉴权白名单**: `POST /api/v1/auth/register`、`POST /api/v1/auth/login`
- **受保护接口**: 请求头必须携带 `Authorization: Bearer <JWT_TOKEN>`
- **用户隔离**: 后端通过拦截器解析 Token 获取 `userId` 并存入 `UserContext`，**所有接口均不从前端接收 `userId`**。

### 0.3 统一响应结构 (`Result<T>`)
除文件下载和 SSE 流式响应外，所有接口均返回以下结构：

```json
{
  "code": 200,
  "message": "success",
  "data": {}
}
```

| 状态码 `code` | 含义 | 前端处理约定 |
| :--- | :--- | :--- |
| `200` | 业务执行成功 | 正常读取 `data` |
| `400` | 参数校验失败 / 业务规则冲突（如金额 `<= 0`、用户名已存在） | 弹出 `message` 错误提示 |
| `401` | 未登录 / Token 过期或无效 | 清除本地 Token 并跳转 `/login` |
| `403` | 越权访问（尝试操作非本人账单或模板） | 弹出 `message` 警告提示 |
| `500` | 服务器内部异常 | 弹出统一系统异常提示 |

---

## 1. 用户鉴权模块 (`AuthController` / `UserController`)

### 1.1 用户注册
- **接口**: `POST /auth/register`
- **鉴权**: 否
- **Request Body**:
```json
{
  "username": "rainan",      // 必填，4-32位字母/数字/下划线，全局唯一
  "password": "Password123", // 必填，6-20位
  "nickname": "Rainan"       // 必填，1-32位显示昵称
}
```
- **Response `data`**:
```json
{
  "userId": 1
}
```

### 1.2 用户登录
- **接口**: `POST /auth/login`
- **鉴权**: 否
- **Request Body**:
```json
{
  "username": "rainan",
  "password": "Password123"
}
```
- **Response `data`**:
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "userId": 1,
  "username": "rainan",
  "nickname": "Rainan"
}
```

### 1.3 获取当前用户信息
- **接口**: `GET /user/me`
- **鉴权**: 是
- **Response `data`**:
```json
{
  "id": 1,
  "username": "rainan",
  "nickname": "Rainan",
  "createdAt": "2026-11-22 10:00:00"
}
```

### 1.4 修改密码
- **接口**: `PUT /user/password`
- **鉴权**: 是
- **Request Body**:
```json
{
  "oldPassword": "Password123", // 必填
  "newPassword": "NewPass456"   // 必填，6-20位，不能与旧密码相同
}
```
- **Response `data`**: `null`

---

## 2. 分类体系模块 (`CategoryController`)

### 2.1 获取内置分类列表
- **接口**: `GET /categories`
- **鉴权**: 是
- **Query 参数**:
  - `type` (Integer, 可选): `1`-支出，`2`-收入；不传则返回全部 13 项分类（按 `type ASC, sort_order ASC` 排序）。
- **Response `data`**:
```json
[
  {
    "id": 1,
    "name": "餐饮美食",
    "type": 1,
    "icon": "Utensils",
    "color": "#FF6B6B",
    "sortOrder": 1
  },
  {
    "id": 11,
    "name": "生活费",
    "type": 2,
    "icon": "Wallet",
    "color": "#2B8A3E",
    "sortOrder": 1
  }
]
```

---

## 3. 账单流水模块 (`RecordController`)

### 3.1 分页查询账单列表
- **接口**: `GET /records`
- **鉴权**: 是
- **Query 参数**:
  - `page` (Integer, 默认 `1`): 页码
  - `size` (Integer, 默认 `10`): 每页条数
  - `startDate` (String, 可选): 开始日期 `YYYY-MM-DD`
  - `endDate` (String, 可选): 结束日期 `YYYY-MM-DD`
  - `type` (Integer, 可选): `1`-支出，`2`-收入
  - `categoryId` (Long, 可选): 分类 ID
  - `keyword` (String, 可选): 备注关键词模糊匹配
- **排序规则**: 默认按 `recordDate DESC, id DESC` 倒序排列。
- **Response `data`**:
```json
{
  "total": 45,
  "page": 1,
  "size": 10,
  "list": [
    {
      "id": 101,
      "categoryId": 1,
      "categoryName": "餐饮美食",
      "categoryIcon": "Utensils",
      "categoryColor": "#FF6B6B",
      "type": 1,
      "amount": 16.50,
      "recordDate": "2026-11-22",
      "remark": "一食堂牛肉面",
      "source": 0, // 0-手动录入, 1-固定模板生成, 2-AI助手记账
      "createdAt": "2026-11-22 12:15:30"
    }
  ]
}
```

### 3.2 新增账单
- **接口**: `POST /records`
- **鉴权**: 是
- **Request Body**:
```json
{
  "categoryId": 1,              // 必填，必须存在于 biz_category
  "type": 1,                    // 必填，1-支出，2-收入（后端需校验与 category.type 一致）
  "amount": 16.50,              // 必填，必须 > 0，最多 2 位小数
  "recordDate": "2026-11-22",   // 必填，格式 YYYY-MM-DD
  "remark": "一食堂牛肉面"       // 可选，最长 200 字符
}
```
- **Response `data`**:
```json
{
  "id": 101
}
```

### 3.3 修改账单
- **接口**: `PUT /records/{id}`
- **鉴权**: 是（仅允许修改当前用户名下记录）
- **Path 参数**: `id` (Long)
- **Request Body**: 同 `3.2 新增账单`
- **Response `data`**: `null`

### 3.4 删除账单
- **接口**: `DELETE /records/{id}`
- **鉴权**: 是（仅允许删除当前用户名下记录）
- **Path 参数**: `id` (Long)
- **Response `data`**: `null`

### 3.5 导出账单 Excel
- **接口**: `GET /records/export`
- **鉴权**: 是
- **Query 参数**: 同 `3.1 分页查询账单列表` 中的 `startDate`、`endDate`、`type`、`categoryId`、`keyword`（无分页参数，导出全部匹配数据）。
- **Response**:
  - Header: `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`
  - Header: `Content-Disposition: attachment; filename="ledger_export_20261122.xlsx"`
  - Body: EasyExcel 生成的二进制流（列：日期、收支类型、分类、金额、来源、备注）。

---

## 4. 月度预算模块 (`BudgetController`)

### 4.1 查询指定月份预算与预警状态
- **接口**: `GET /budgets`
- **鉴权**: 是
- **Query 参数**:
  - `month` (String, 必填): 目标月份 `YYYY-MM`（如 `"2026-11"`）
- **业务计算逻辑**:
  - `usedAmount`: 当月 `type = 1`（支出）的累计金额。
  - `remainingAmount`: `budgetAmount - usedAmount`（超支时可为负数，前端展示超支金额）。
  - `usageRate`: `(usedAmount / budgetAmount) * 100`，保留 2 位小数。
  - `dailyAvailable`: 若查询当月，为 `max(0, remainingAmount) / 当月剩余天数(含今天)`；若为历史月份，为 `0.00`；若为未来月份，为 `budgetAmount / 该月总天数`。
  - `alertLevel`:
    - 未设置预算 (`hasBudget = false`): `"NONE"`
    - `usageRate < 80`: `"NORMAL"`
    - `80 <= usageRate <= 100`: `"WARNING"`
    - `usageRate > 100`: `"EXCEEDED"`
- **Response `data`（已设置预算）**:
```json
{
  "hasBudget": true,
  "targetMonth": "2026-11",
  "budgetAmount": 2000.00,
  "usedAmount": 1650.00,
  "remainingAmount": 350.00,
  "dailyAvailable": 38.89,
  "usageRate": 82.50,
  "alertLevel": "WARNING"
}
```
- **Response `data`（未设置预算）**:
```json
{
  "hasBudget": false,
  "targetMonth": "2026-11",
  "budgetAmount": 0.00,
  "usedAmount": 1650.00,
  "remainingAmount": 0.00,
  "dailyAvailable": 0.00,
  "usageRate": 0.00,
  "alertLevel": "NONE"
}
```

### 4.2 设置或更新月度总预算
- **接口**: `POST /budgets`
- **鉴权**: 是（存在则更新，不存在则新增）
- **Request Body**:
```json
{
  "targetMonth": "2026-11", // 必填，格式 YYYY-MM
  "amount": 2000.00         // 必填，必须 > 0
}
```
- **Response `data`**: `null`

---

## 5. 周期性固定支出模板模块 (`RecurringTemplateController`)

### 5.1 获取固定支出模板列表
- **接口**: `GET /templates`
- **鉴权**: 是
- **Response `data`**:
```json
[
  {
    "id": 1,
    "categoryId": 5,
    "categoryName": "生活日用",
    "categoryColor": "#20C997",
    "title": "校园网月租",
    "amount": 30.00,
    "billingDay": 1,
    "autoGenerate": 1,               // 1-开启自动生成, 0-仅手动触发
    "lastGeneratedMonth": "2026-11", // 最近自动入账月份，未生成过为 null
    "remark": "联通校园宽带"
  }
]
```

### 5.2 新增固定支出模板
- **接口**: `POST /templates`
- **鉴权**: 是
- **Request Body**:
```json
{
  "categoryId": 5,            // 必填，仅限支出类分类 (type = 1)
  "title": "校园网月租",       // 必填，1-50字符
  "amount": 30.00,            // 必填，> 0
  "billingDay": 1,            // 必填，整数 1-31
  "autoGenerate": 1,          // 必填，0 或 1
  "remark": "联通校园宽带"     // 可选，最长 200 字符
}
```
- **Response `data`**:
```json
{
  "id": 1
}
```

### 5.3 修改固定支出模板
- **接口**: `PUT /templates/{id}`
- **鉴权**: 是
- **Path 参数**: `id` (Long)
- **Request Body**: 同 `5.2 新增固定支出模板`
- **Response `data`**: `null`

### 5.4 删除固定支出模板
- **接口**: `DELETE /templates/{id}`
- **鉴权**: 是
- **Path 参数**: `id` (Long)
- **Response `data`**: `null`

### 5.5 手动一键生成账单
- **接口**: `POST /templates/{id}/trigger`
- **鉴权**: 是
- **Path 参数**: `id` (Long)
- **Request Body** (可选):
```json
{
  "recordDate": "2026-11-22" // 可选，不传默认取当天日期
}
```
- **业务逻辑**: 依据模板金额、分类及 `[固定支出] {title} {remark}` 备注，向 `biz_record` 插入一条 `source = 1` 的支出记录（手动触发不受 `lastGeneratedMonth` 限制，可随时补录）。
- **Response `data`**:
```json
{
  "recordId": 102
}
```

---

## 6. 复盘看板统计模块 (`AnalyticsController`)

### 6.1 月度收支核心概览
- **接口**: `GET /analytics/overview`
- **鉴权**: 是
- **Query 参数**: `month` (String, 必填, `YYYY-MM`)
- **Response `data`**:
```json
{
  "month": "2026-11",
  "totalExpense": 1650.00, // 当月支出总额
  "totalIncome": 2500.00,  // 当月收入总额
  "balance": 850.00,       // 当月结余 (totalIncome - totalExpense)
  "expenseCount": 42,      // 支出笔数
  "incomeCount": 2         // 收入笔数
}
```

### 6.2 多类别累计消耗排行（支持环形图与类别累计复盘）
- **接口**: `GET /analytics/category-ranking`
- **鉴权**: 是
- **Query 参数**:
  - `startDate` (String, 必填, `YYYY-MM-DD`)
  - `endDate` (String, 必填, `YYYY-MM-DD`)
- **业务规则**: 仅统计 `type = 1`（支出）的分类，按 `totalAmount DESC` 降序排列；`budgetRatio` 仅当查询区间属于单个自然月且该月已设预算时计算，否则返回 `null`。
- **Response `data`**:
```json
[
  {
    "categoryId": 1,
    "categoryName": "餐饮美食",
    "categoryIcon": "Utensils",
    "color": "#FF6B6B",
    "totalAmount": 820.00,  // 该类别累计消耗金额
    "count": 28,            // 该类别消费笔数
    "expenseRatio": 49.70,  // 占区间总支出百分比 (%)
    "budgetRatio": 41.00    // 占当月总预算百分比 (%)，无预算时为 null
  }
]
```

### 6.3 月度消费日历热力图 & 零消费统计
- **接口**: `GET /analytics/heatmap`
- **鉴权**: 是
- **Query 参数**: `month` (String, 必填, `YYYY-MM`)
- **业务规则**:
  - 返回该月每一天的支出总额（仅统计 `type = 1`，无消费日期补 `0.00`）。
  - `zeroExpenseDays`: 统计从月初至 `min(月末最后一天, 今天)` 之间 `amount == 0` 的天数（未来日期不计入零消费打卡）。
- **Response `data`**:
```json
{
  "month": "2026-11",
  "zeroExpenseDays": 5,
  "dailyList": [
    { "date": "2026-11-01", "amount": 45.50 },
    { "date": "2026-11-02", "amount": 0.00 }
  ]
}
```

### 6.4 单月每日支出趋势折线图
- **接口**: `GET /analytics/daily-trend`
- **鉴权**: 是
- **Query 参数**: `month` (String, 必填, `YYYY-MM`)
- **Response `data`**:
```json
[
  { "date": "2026-11-01", "amount": 45.50 },
  { "date": "2026-11-02", "amount": 0.00 }
]
```

### 6.5 近 N 个月收支对比柱状图
- **接口**: `GET /analytics/monthly-comparison`
- **鉴权**: 是
- **Query 参数**:
  - `months` (Integer, 可选, 默认 `6`, 范围 `3-12`): 向前追溯的月数（含当前月）。
- **Response `data`**:
```json
[
  { "month": "2026-06", "expense": 1520.00, "income": 2000.00 },
  { "month": "2026-07", "expense": 1380.00, "income": 2000.00 },
  { "month": "2026-11", "expense": 1650.00, "income": 2500.00 }
]
```

---

## 7. Spring AI 财务管家与模型配置模块 (`AiController`)

### 7.1 AI 对话与一句话智能记账 (SSE 流式)
- **接口**: `POST /ai/chat`
- **鉴权**: 是（后端优先读取当前用户在 `biz_ai_config` 中配置的 `baseUrl`、`apiKey`、`modelName` 动态构建 `ChatClient`；若未配置则回退至系统默认配置或提示先配置 API Key）
- **Request Body**:
```json
{
  "conversationId": "550e8400-e29b-41d4-a716-446655440000", // 必填，前端生成的会话UUID（用于多轮追问记忆）
  "message": "中午在二食堂吃麻辣烫花了18.5元"                // 必填，用户自然语言输入
}
```
- **Response**:
  - Header: `Content-Type: text/event-stream; charset=UTF-8`
  - 数据流格式（标准 SSE `data:` 帧，以 `[DONE]` 结束）：
    ```text
    data: {"type":"text","content":"已为你记录一笔支出："}

    data: {"type":"text","content":"餐饮美食 18.50 元（二食堂麻辣烫）。"}

    data: {"type":"action_refresh","content":"RECORD_CREATED"}

    data: [DONE]
    ```
  - **前端刷新约定**: 当流中出现 `"type": "action_refresh"` 时，前端自动静默刷新账单列表与看板统计数据。

### 7.2 一键生成《月度消费诊断报告》
- **接口**: `POST /ai/diagnosis`
- **鉴权**: 是
- **Request Body**:
```json
{
  "month": "2026-11",    // 必填，目标诊断月份 YYYY-MM
  "forceRefresh": false  // 可选，false 时若当天已生成过报告可直接返回缓存；true 时强制重新调用大模型生成并入库
}
```
- **业务逻辑**: 后端聚合目标月份的总收支、预算执行率、零消费天数、分类排行 Top 5、单笔最高消费及上月环比数据，注入 Prompt Template 调用 Spring AI 生成结构化 Markdown 诊断报告，并写入 `biz_ai_report`。
- **Response `data`**:
```json
{
  "reportId": 5,
  "targetMonth": "2026-11",
  "content": "### 2026年11月消费诊断报告\n\n#### 1. 整体健康度评估\n本月累计支出 1650.00 元...",
  "createdAt": "2026-11-22 22:45:00"
}
```

### 7.3 获取指定月份最新存档诊断报告
- **接口**: `GET /ai/diagnosis/latest`
- **鉴权**: 是
- **Query 参数**: `month` (String, 必填, `YYYY-MM`)
- **Response `data`**: 同 `7.2` 响应结构（若该月从未生成过报告，`data` 返回 `null`）。

### 7.4 获取当前用户 AI 模型配置
- **接口**: `GET /ai/config`
- **鉴权**: 是
- **业务逻辑**: 若用户尚未保存过配置，返回系统默认值；已配置时 `apiKey` 建议做脱敏返回（如 `sk-****89ab`），若前端未修改脱敏串直接保存，后端保持原 Key 不变。
- **Response `data`**:
```json
{
  "baseUrl": "[https://api.deepseek.com/v1](https://api.deepseek.com/v1)",
  "apiKey": "sk-****89ab",
  "hasApiKey": true,
  "modelName": "deepseek-chat"
}
```

### 7.5 保存或更新 AI 模型配置
- **接口**: `PUT /ai/config`
- **鉴权**: 是
- **Request Body**:
```json
{
  "baseUrl": "[https://api.deepseek.com/v1](https://api.deepseek.com/v1)", // 必填，OpenAI兼容接口地址
  "apiKey": "sk-xxxxxxxxxxxxxxxxxxxxxxxx",  // 必填（若包含 '****' 则表示未改动原密钥）
  "modelName": "deepseek-chat"              // 必填，选定的模型名称
}
```
- **Response `data`**: `null`

### 7.6 从云端自动拉取可用模型列表
- **接口**: `POST /ai/models`
- **鉴权**: 是
- **业务逻辑**: 后端代理向 `{baseUrl}/models` 发起 HTTP GET 请求（Header 携带 `Authorization: Bearer {apiKey}`；若 `apiKey` 为脱敏占位符则自动读取数据库已存真实密钥），解析 OpenAI 标准响应 `data[].id` 并按字母排序返回，解决前端浏览器直连第三方 API 的 CORS 跨域问题。
- **Request Body**:
```json
{
  "baseUrl": "[https://api.deepseek.com/v1](https://api.deepseek.com/v1)", // 必填
  "apiKey": "sk-xxxxxxxxxxxxxxxxxxxxxxxx"   // 必填
}
```
- **Response `data`**:
```json
[
  "deepseek-chat",
  "deepseek-reasoner"
]
```

---

## 8. 附录：Spring AI `@Tool` 函数调用契约 (`LedgerAiTools`)

后端在配置 `ChatClient` 时注册以下 3 个 `@Tool` 方法（**必须通过 `UserContext.getCurrentUserId()` 获取当前用户，严禁将 `userId` 暴露为大模型入参**）：

| Tool 方法名 | 触发场景描述 (`@Tool description`) | 入参定义 | 返回值约定 |
| :--- | :--- | :--- | :--- |
| `createLedgerRecord` | 当用户明确表达记账意图且包含具体金额时调用，将自然语言转换为账单入库。 | `type` (Integer: 1支出/2收入)<br>`categoryName` (String: 必须严格匹配内置13个分类名之一)<br>`amount` (BigDecimal: 必须大于0)<br>`recordDate` (String: `YYYY-MM-DD`，未提及默认当天)<br>`remark` (String: 消费内容摘要) | 返回入库成功确认信息（含分类、金额、日期），同时通过请求上下文标记 `recordCreated = true` 通知 SSE 发送刷新事件。 |
| `queryPeriodSummary` | 当用户询问某段时间（如本周、本月、上个月）花了多少钱、某分类累计消费或预算剩余情况时调用。 | `startDate` (String: `YYYY-MM-DD`)<br>`endDate` (String: `YYYY-MM-DD`)<br>`categoryName` (String, 可选: 指定分类名) | 返回该区间总支出、总收入、预算剩余及各分类消费汇总 JSON 字符串。 |
| `queryRecentRecords` | 当用户询问最近几笔消费记录、核对刚刚是否记账成功或查询某关键词历史账单时调用。 | `limit` (Integer: 查询条数，默认 10，最大 20)<br>`keyword` (String, 可选: 备注关键词) | 返回最近匹配的账单列表（日期、分类、金额、备注）JSON 字符串。 |

### System Prompt 约束要点
1. 注入当前服务器日期（`Today is {currentDate}`），用于准确推算“昨天”、“前天”、“本周”、“本月”。
2. 明确列出内置 13 个合法分类名称，要求模型自动完成语义映射（例如“买奶茶” -> `零食饮料`，“买考研资料” -> `学习资料`，“发生活费” -> `生活费`）。
3. **安全兜底**：若用户只说“今天吃午饭了”但未说明金额，禁止调用 `createLedgerRecord` 猜测金额，必须先礼貌追问具体金额。