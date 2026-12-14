# CountDiary API 契约文档 (`docs/API.md`)

> 本文档为 `CountDiary` 前后端开发与 AI 编码代理的**唯一接口契约标准**。所有 DTO、VO、Controller 路径及前端 Axios 请求必须严格遵守本文档的字段命名与类型定义。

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
  "username": "rainan",      // 必填，4-32位字母/数字/下划线，全局唯一（不区分大小写）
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
  "nickname": "Rainan",
  "role": 0, // 0-普通用户，1-管理员
  "defaultPassword": false // 是否仍在使用默认密码（123456）
}
```
- **业务规则**: `status = 0` 的禁用账号返回 `403` 与「该账号已被管理员禁用」；已登录账号被禁用后，后续携带 Token 的请求同样返回 `403`。登录成功会刷新 `last_active_at`、`active_days`、`streak_days`。

### 1.3 获取当前用户信息
- **接口**: `GET /user/me`
- **鉴权**: 是
- **Response `data`**:
```json
{
  "id": 1,
  "username": "rainan",
  "nickname": "Rainan",
  "role": 0,
  "status": 1,
  "activeDays": 21,
  "streakDays": 6,
  "lastActiveAt": "2026-12-05 09:12:00",
  "createdAt": "2026-11-22 10:00:00"
}
```

### 1.4 修改密码
- **接口**: `PUT /user/password`
- **鉴权**: 是
- **说明**: 修改成功后该用户令牌版本号 +1，**此前签发的所有 token 立即失效**，需用新密码重新登录。
- **Request Body**:
```json
{
  "oldPassword": "Password123", // 必填
  "newPassword": "NewPass456"   // 必填，6-20位，不能与旧密码相同
}
```
- **Response `data`**: `null`

### 1.5 修改当前用户资料
- **接口**: `PUT /user/profile`
- **鉴权**: 是
- **Request Body**:
```json
{
  "nickname": "新的昵称" // 必填，1-32 字符
}
```
- **Response `data`**: 同 `1.3 获取当前用户信息`，返回更新后的用户信息。

### 1.6 获取连续记账打卡与成就徽章
- **接口**: `GET /user/achievements`
- **鉴权**: 是
- **业务规则**:
  - `activeDays`、`streakDays`、`lastActiveAt` 与 `sys_user` 同步维护；登录成功与新增账单都会刷新（同一自然日只计一次）。
  - 徽章由后端计算，`progress >= target` 即 `unlocked = true`。
  - 内置徽章：初次打卡（活跃 ≥ 1 天）、七日同行（连续 ≥ 7 天）、月度坚持（连续 ≥ 30 天）、百笔记录（累计支出账单 ≥ 100 笔）、心愿达成（小金库余额 ≥ 当前心愿目标）。
- **Response `data`**:
```json
{
  "activeDays": 21,
  "streakDays": 6,
  "lastActiveAt": "2026-12-05 09:12:00",
  "totalRecords": 68,
  "badges": [
    {
      "code": "FIRST_CHECKIN",
      "name": "初次打卡",
      "description": "首次登录或记账即解锁",
      "icon": "spark",
      "unlocked": true,
      "progress": 21.00,
      "target": 1.00,
      "unit": "天"
    },
    {
      "code": "STREAK_7",
      "name": "七日同行",
      "description": "连续记账满 7 天",
      "icon": "flame",
      "unlocked": false,
      "progress": 6.00,
      "target": 7.00,
      "unit": "天"
    }
  ]
}
```

### 1.7 退出登录
- **接口**: `POST /auth/logout`
- **鉴权**: 是
- **说明**: 退出成功后该用户令牌版本号 +1，**该用户所有已签发的 token 立即失效**，前端应清除本地 Token 并跳转登录页。
- **Response `data`**: `null`

---

## 2. 分类体系模块 (`CategoryController`)

### 2.1 获取分类列表（系统分类 + 当前用户自定义分类）
- **接口**: `GET /categories`
- **鉴权**: 是
- **Query 参数**:
  - `type` (Integer, 可选): `1`-支出，`2`-收入；**不传默认返回 `type = 1` 的支出分类**。
- **排序规则**: `is_system DESC, sort_order ASC, id ASC`。
- **Response `data`**:
```json
[
  {
    "id": 1,
    "name": "餐饮美食",
    "type": 1,
    "icon": "Utensils",
    "color": "#FF6B6B",
    "sortOrder": 1,
    "isSystem": 1,
    "custom": false
  }
]
```

### 2.2 新增当前用户自定义分类
- **接口**: `POST /categories`
- **鉴权**: 是
- **Request Body**:
```json
{
  "name": "宠物开销",      // 必填，1-20 字符；同 type 下不可与系统分类或本人已有分类重名
  "type": 1,              // 必填，1-支出，2-收入
  "icon": "HeartPulse",   // 必填，1-50 位字母/数字/下划线/短横线
  "color": "#D47A55",     // 必填，#RRGGBB 六位十六进制色值
  "sortOrder": 100        // 可选，0-9999，默认自动追加到当前末尾
}
```
- **Response `data`**:
```json
{
  "id": 14
}
```

### 2.3 修改当前用户自定义分类
- **接口**: `PUT /categories/{id}`
- **鉴权**: 是（仅允许修改当前用户自己的自定义分类；修改系统分类或他人分类返回 `403`）
- **Path 参数**: `id` (Long)
- **Request Body**: 同 `2.2 新增当前用户自定义分类`（已被账单或模板引用的分类不可修改 `type`）
- **Response `data`**: `null`

### 2.4 删除当前用户自定义分类
- **接口**: `DELETE /categories/{id}`
- **鉴权**: 是（仅允许删除当前用户自己的自定义分类；删除系统分类或他人分类返回 `403`）
- **Path 参数**: `id` (Long)
- **业务规则**: 若该分类已被正常账单、回收站账单（`deleted = 1`）或固定支出模板引用，返回 `400` 禁止删除。
- **Response `data`**: `null`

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
  - `categoryId` (Long, 可选): 分类 ID
  - `keyword` (String, 可选): 备注关键词模糊匹配
- **排序规则**: 默认按 `recordDate DESC, id DESC` 倒序排列。
- **业务规则**: 账单流水只记录日常消费支出，后端固定按 `type = 1` 过滤与返回。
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
      "type": 1, // 固定为 1（支出）
      "amount": 16.50,
      "recordDate": "2026-11-22",
      "remark": "一食堂牛肉面",
      "moodTag": "刚需",
      "receiptPath": "u1_3f8a9b2c1d4e4a5b9c6d7e8f9a0b1c2d.jpg",
      "source": 0, // 0-手动录入, 1-固定模板生成, 2-AI助手记账, 3-Excel导入
      "createdAt": "2026-11-22 12:15:30",
      "deletedAt": null // 正常账单为 null，回收站账单为移入时间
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
  "categoryId": 1,                                         // 必填，必须存在于 biz_category 且为支出分类 (type = 1)
  "amount": 16.50,                                         // 必填，必须 > 0，最多 2 位小数
  "recordDate": "2026-11-22",                              // 必填，格式 YYYY-MM-DD
  "remark": "一食堂牛肉面",                                  // 可选，最长 200 字符
  "moodTag": "刚需",                                        // 可选：刚需/社交/犒劳/冲动
  "receiptPath": "u1_3f8a9b2c1d4e4a5b9c6d7e8f9a0b1c2d.jpg" // 可选，需为当前用户已上传的消费凭证标识
}
```
- **业务规则**: 不再接收 `type` 字段，后端固定写入 `type = 1`（支出）；传入收入分类返回 `400`；若传入非本人或非法的 `receiptPath` 返回 `403` / `400`。
- **Response `data`**:
```json
{
  "id": 101
}
```

### 3.3 修改账单
- **接口**: `PUT /records/{id}`
- **鉴权**: 是（仅允许修改当前用户名下未删除记录）
- **Path 参数**: `id` (Long)
- **Request Body**: 同 `3.2 新增账单`（`receiptPath` 传 `null` 或空串表示移除凭证）
- **Response `data`**: `null`

### 3.4 移入回收站（软删除账单）
- **接口**: `DELETE /records/{id}`
- **鉴权**: 是（仅允许软删除当前用户名下未删除记录）
- **Path 参数**: `id` (Long)
- **业务规则**: 设置 `deleted = 1` 与 `deleted_at = 当前时间`。移入回收站后，该账单不再计入常规列表、导出、预算、统计、小金库月末结余、成就、AI 分析与后台概览。
- **Response `data`**: `null`

### 3.5 导出账单 Excel
- **接口**: `GET /records/export`
- **鉴权**: 是
- **Query 参数**: 同 `3.1 分页查询账单列表` 中的 `startDate`、`endDate`、`categoryId`、`keyword`（无分页参数，导出全部匹配未删除数据）。
- **Response**:
  - Header: `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`
  - Header: `Content-Disposition: attachment; filename="CountDiary_export_20261122.xlsx"`
  - Body: EasyExcel 生成的二进制流（列：日期、分类、金额、来源、备注）。

### 3.6 分页查询回收站账单
- **接口**: `GET /records/trash`
- **鉴权**: 是
- **Query 参数**:
  - `page` (Integer, 默认 `1`)
  - `size` (Integer, 默认 `10`)
- **排序规则**: 按 `deleted_at DESC, id DESC` 倒序排列。
- **Response `data`**: 同 `3.1` 的 `PageVO<RecordVO>`，每条记录包含非空的 `deletedAt` 字段。

### 3.7 恢复回收站账单
- **接口**: `POST /records/{id}/restore`
- **鉴权**: 是（仅允许恢复当前用户回收站中的记录，越权返回 `403`）
- **Path 参数**: `id` (Long)
- **业务规则**: 将 `deleted` 重置为 `0`、`deleted_at` 置为 `NULL`，恢复后重新计入统计与预算。
- **Response `data`**: `null`

### 3.8 彻底删除回收站账单
- **接口**: `DELETE /records/{id}/permanent`
- **鉴权**: 是（仅允许彻底删除当前用户回收站中的记录，越权返回 `403`）
- **Path 参数**: `id` (Long)
- **业务规则**: 物理删除 `biz_record` 记录，并同步清理关联的本地消费凭证文件（若存在且无其他账单引用）。
- **Response `data`**: `null`

### 3.9 清空回收站
- **接口**: `DELETE /records/trash`
- **鉴权**: 是
- **业务规则**: 物理删除当前用户回收站中的全部账单，并清理关联的本地消费凭证文件。
- **Response `data`**: `null`

### 3.10 上传消费凭证图片
- **接口**: `POST /records/receipt`
- **鉴权**: 是
- **Request**: `multipart/form-data`，字段名 `file`
- **校验规则**: 仅允许 `jpg` / `jpeg` / `png` / `webp` 图片（校验扩展名、MIME 与文件魔数），大小 `<= 5MB`。按当前 `userId` 分目录并采用 `u{userId}_{uuid}.{ext}` 命名存储。
- **Response `data`**:
```json
{
  "receiptPath": "u1_3f8a9b2c1d4e4a5b9c6d7e8f9a0b1c2d.jpg",
  "previewUrl": "/api/v1/records/receipts/u1_3f8a9b2c1d4e4a5b9c6d7e8f9a0b1c2d.jpg"
}
```

### 3.11 鉴权预览消费凭证图片
- **接口**: `GET /records/receipts/{filename}`
- **鉴权**: 是（受 `AuthInterceptor` 保护，仅允许凭证所属用户本人访问；禁止匿名访问与 `../` 路径穿越）
- **Path 参数**: `filename` (String，格式 `u{userId}_{uuid}.{ext}`)
- **Response**: 图片二进制流，响应头包含对应的 `Content-Type`（`image/jpeg` / `image/png` / `image/webp`）。

### 3.12 下载账单批量导入模板
- **接口**: `GET /records/import-template`
- **鉴权**: 是
- **Response**:
  - Header: `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`
  - Header: `Content-Disposition: attachment; filename="CountDiary_import_template.xlsx"`
  - Body: EasyExcel 生成的标准模板（Sheet 1「账单导入模板」含列：`消费日期(YYYY-MM-DD)`、`支出分类`、`金额`、`消费标签(可选：刚需/社交/犒劳/冲动)`、`备注(可选)` 与示例行；Sheet 2「填写说明」附字段规则与当前用户可用支出分类清单）。

### 3.13 批量导入账单 Excel
- **接口**: `POST /records/import`
- **鉴权**: 是
- **Request**: `multipart/form-data`，字段名 `file`（仅允许 `.xlsx` / `.xls`，大小 `<= 5MB`，单次最多 `2000` 行数据）。
- **业务规则**:
  - 强绑定 `UserContext` 中的当前用户，写入 `type = 1`、`source = 3`（Excel 导入）、`deleted = 0`、`receiptPath = null`。
  - 采用「全量校验、原子入库」策略：任一行校验失败均整批拒绝入库，返回结构化错误明细（最多前 50 条）；全部通过时在同一事务中原子入库并刷新用户活跃打卡。
  - 分类名称必须匹配当前用户可见支出分类（系统内置支出分类 + 当前用户自定义支出分类，`type = 1`）。
- **Response `data`**:
```json
{
  "success": true,
  "totalRows": 12,
  "importedCount": 12,
  "errorCount": 0,
  "errors": []
}
```
- **存在校验错误时的 Response `data`（整批未入库）**:
```json
{
  "success": false,
  "totalRows": 12,
  "importedCount": 0,
  "errorCount": 2,
  "errors": [
    { "rowNum": 3, "reason": "日期格式不正确，请使用 YYYY-MM-DD" },
    { "rowNum": 7, "reason": "金额必须大于 0 且最多 2 位小数" }
  ]
}
```

---

## 4. 月度生活费预算模块 (`BudgetController`)

> 每月生活费直接作为该月的支出预算上限，`biz_budget.amount` 即“本月生活费额度”。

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
- **业务逻辑**: 依据模板金额、分类及 `[固定支出] {title} {remark}` 备注，向 `biz_record` 插入一条 `source = 1` 的支出记录（手动触发不受 `lastGeneratedMonth` 限制，可随时补录；若触发日期所在月份不早于现有 `lastGeneratedMonth`，同步推进该字段以避免当月待办提醒重复出现）。
- **Response `data`**:
```json
{
  "recordId": 102
}
```

---

## 6. 复盘看板统计模块 (`AnalyticsController`)

### 6.1 月度生活费复盘核心概览
- **接口**: `GET /analytics/overview`
- **鉴权**: 是
- **Query 参数**: `month` (String, 必填, `YYYY-MM`)
- **业务规则**:
  - `budgetAmount`: 当月 `biz_budget.amount`（本月生活费额度），未设置时为 `0.00`。
  - `remainingBudget`: `budgetAmount - totalExpense`，超支时可为负数；未设置预算时为 `0.00`。
  - `zeroExpenseDays`: 从月初至 `min(月末, 今天)` 之间没有支出的天数（未来日期不计入）。
- **Response `data`**:
```json
{
  "month": "2026-11",
  "hasBudget": true,
  "budgetAmount": 1500.00,
  "totalExpense": 1180.50,
  "remainingBudget": 319.50,
  "expenseCount": 42,
  "zeroExpenseDays": 5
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

### 6.5 近 N 个月生活费 vs 支出对比柱状图
- **接口**: `GET /analytics/monthly-comparison`
- **鉴权**: 是
- **Query 参数**:
  - `months` (Integer, 可选, 默认 `6`, 范围 `3-12`): 向前追溯的月数（含当前月）。
- **业务规则**: 每月 `budget` 取该月 `biz_budget.amount`，未设置预算时为 `0.00`；`expense` 为该月实际支出。
- **Response `data`**:
```json
[
  { "month": "2026-06", "budget": 1500.00, "expense": 1520.00 },
  { "month": "2026-07", "budget": 1500.00, "expense": 1380.00 },
  { "month": "2026-11", "budget": 1700.00, "expense": 1180.50 }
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
  - **前端刷新约定**: 当流中出现 `"type": "action_refresh"` 时，前端自动静默刷新：
    - `"content": "RECORD_CREATED"`：刷新账单列表与看板统计。
    - `"content": "VAULT_UPDATED"`：刷新看板小金库卡片与小金库明细。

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
- **业务逻辑**:
  - 若当前用户保存了个人 API Key（`use_default = 0`），返回脱敏密钥（如 `sk-****89ab`）与个人配置，`usingDefault = false`。
  - 若当前用户主动选用了全站默认配置（`use_default = 1`），且管理员开启了全站默认 AI（`sys_ai_default_config.enabled = 1`），则返回 `hasApiKey = true`、`usingDefault = true`、`modelName = "系统默认"`；**`baseUrl`、`apiKey` 返回空串，且不向普通用户暴露真实模型型号**。
  - 若用户未配置（或已清除配置），即使管理员开启了全站默认 AI，也不会自动生效：`hasApiKey = false`、`usingDefault = false`，仅通过 `defaultAvailable` 标识管理员是否已提供默认配置。
- **Response `data`**:
```json
{
  "baseUrl": "https://api.deepseek.com/v1",
  "apiKey": "sk-****89ab",
  "hasApiKey": true,
  "modelName": "deepseek-chat",
  "usingDefault": false,
  "defaultAvailable": true,
  "defaultModelName": "gpt-4o-mini"
}
```

### 7.5 保存或更新 AI 模型配置
- **接口**: `PUT /ai/config`
- **鉴权**: 是
- **Request Body**:
```json
{
  "baseUrl": "https://api.deepseek.com/v1", // 必填，OpenAI兼容接口地址
  "apiKey": "sk-xxxxxxxxxxxxxxxxxxxxxxxx",  // 必填（若包含 '****' 则表示未改动原密钥）
  "modelName": "deepseek-chat"              // 必填，选定的模型名称
}
```
- **Response `data`**: `null`

### 7.5.1 选用全站默认 AI 配置
- **接口**: `POST /ai/config/use-default`
- **鉴权**: 是
- **业务逻辑**: 校验管理员已启用且配置好全站默认 AI（否则返回 `400`），将当前用户的 `biz_ai_config` 切换为 `use_default = 1`。
- **Response `data`**: `null`

### 7.5.2 清除当前用户 AI 配置
- **接口**: `DELETE /ai/config`
- **鉴权**: 是
- **业务逻辑**: 删除当前用户在 `biz_ai_config` 中的配置（无论此前是个人配置还是选用全站默认，清除后均回到未配置状态）。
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

### 7.7 AI 智能分类预算建议
- **接口**: `POST /ai/budget-suggestion`
- **鉴权**: 是（使用当前用户在 `biz_ai_config` 中配置的模型；未配置时返回 `400` 提示先配置 API Key）
- **业务逻辑**:
  - 汇总截至目标月（目标月在未来时以当前月为终点）的最近 6 个自然月支出数据，按分类统计合计、月均与笔数，并复用 `monthlyComparison` 的历史预算/支出作为上下文。
  - 目标月没有历史账单时返回 `400`。
  - 调用大模型生成分类预算，后端校验分类名称必须命中内置 10 项支出分类，金额统一 `BigDecimal` 保留两位小数；解析失败返回 `500`。
  - 返回普通 JSON（非流式），前端可一键将 `totalSuggested` 带入月度生活费总额后微调。
- **Request Body**:
```json
{
  "targetMonth": "2026-12" // 必填，YYYY-MM
}
```
- **Response `data`**:
```json
{
  "targetMonth": "2026-12",
  "totalSuggested": 1680.00,
  "historyMonths": 6,
  "summary": "近 6 个月月均支出 1860.00 元，优先压缩零食与娱乐，刚需分类保持稳定。",
  "categories": [
    {
      "categoryId": 1,
      "categoryName": "餐饮美食",
      "categoryIcon": "Utensils",
      "color": "#FF6B6B",
      "averageMonthlyAmount": 760.00,
      "suggestedAmount": 700.00,
      "reason": "近 6 个月月均 760 元，以食堂为主可压缩到 700 元。"
    }
  ]
}
```

---

## 8. 小金库模块 (`VaultController`)

> 小金库是生活费之外的专项攒钱账户，与日常消费流水物理隔离。奖学金、兼职、红包、闲鱼回血以及月末未花完的生活费结余统一进入小金库，不计入日常账单流水。
> 多目标升级后，每个心愿目标对应一个独立子账本；流水通过 `goalId` 归属目标，余额、进度、剩余均按目标隔离计算，取出不能超过「该目标」余额。
> - `type`: `1`-存入，`2`-取出/心愿兑换
> - `sourceTag` 固定枚举：存入为 `兼职奖学金`、`月末结余转入`、`红包回血`、`其他存入`；支取为 `心愿支取`
> - 所有金额使用 `BigDecimal`（对应 `DECIMAL(10,2)`），Java 层通过 `LedgerMath` 聚合。

### 8.1 小金库概览（合计 + 目标总览）
- **接口**: `GET /vault/summary`
- **鉴权**: 是
- **业务规则**:
  - `totalBalance`: 所有目标「`Σ type=1` - `Σ type=2`」的合计余额。
  - `goalAmount`: 所有目标 `targetAmount` 的合计。
  - `progressRate`: `totalBalance / goalAmount * 100`，保留 2 位小数；可超过 100。
  - `goals`: 目标总览，字段与 `GET /vault/goals` 完全一致。
  - `lastMonthSurplus`: 上月生活费额度减去上月实际支出后的正结余；上月未设置生活费、无结余或已转入时为 `0.00`。
  - `records`: 跨目标最近 10 笔流水，按 `recordDate DESC, id DESC` 排序，含 `goalId` 与 `goalName`。
- **Response `data`**:
```json
{
  "totalBalance": 1300.00,
  "goalAmount": 9500.00,
  "progressRate": 13.68,
  "lastMonth": "2026-11",
  "lastMonthSurplus": 319.50,
  "goals": [
    {
      "id": 14,
      "name": "买 iPad",
      "targetAmount": 5000.00,
      "balance": 1300.00,
      "progressRate": 26.00,
      "remaining": 3700.00,
      "recordCount": 3,
      "icon": "📱",
      "color": "#5C7CFA",
      "status": 1
    }
  ],
  "records": [
    {
      "id": 36,
      "goalId": 14,
      "goalName": "买 iPad",
      "type": 1,
      "sourceTag": "月末结余转入",
      "amount": 500.00,
      "recordDate": "2026-12-06",
      "remark": "2026-11 生活费结余转入",
      "createdAt": "2026-12-06 17:32:00"
    }
  ]
}
```

### 8.2 目标总览
- **接口**: `GET /vault/goals`
- **鉴权**: 是
- **业务规则**:
  - 仅返回当前用户的目标，按 `sort_order ASC, id ASC` 排序。
  - `balance`：该目标下 `Σ type=1` - `Σ type=2`。
  - `progressRate`：`balance / targetAmount * 100`，保留 2 位小数，可超过 100。
  - `remaining`：`max(targetAmount - balance, 0)`，已达成时为 `0.00`。
  - `recordCount`：该目标下流水笔数。
  - 用户没有任何目标时，服务端自动补一个默认目标「心愿目标」，金额取 `sys_user.vault_goal`（默认 `1000.00`）。
- **Response `data`**:
```json
[
  {
    "id": 14,
    "name": "买 iPad",
    "targetAmount": 5000.00,
    "balance": 1300.00,
    "progressRate": 26.00,
    "remaining": 3700.00,
    "recordCount": 3,
    "icon": "📱",
    "color": "#5C7CFA",
    "status": 1
  }
]
```

### 8.3 新建心愿目标
- **接口**: `POST /vault/goals`
- **鉴权**: 是
- **Request Body**:
```json
{
  "name": "旅行基金",          // 必填，1-32 个字符，前后空白自动去除
  "targetAmount": 3000.00,    // 必填，> 0，最多 8 位整数、2 位小数
  "icon": "✈️",               // 可选，最长 50 个字符，emoji 或图标名
  "color": "#20C997"          // 可选，最长 16 个字符
}
```
- **业务规则**: 目标强制归属当前 JWT 用户，`sort_order` 自动追加到末尾，`status` 默认 `1`。
- **Response `data`**:
```json
{
  "id": 15
}
```

### 8.4 更新心愿目标
- **接口**: `PUT /vault/goals/{id}`
- **鉴权**: 是（仅允许操作当前用户目标）
- **Request Body**（字段均可选，至少传一个）:
```json
{
  "name": "日本旅行",         // 可选，1-32 个字符
  "targetAmount": 3500.00,   // 可选，> 0
  "icon": "🗾",              // 可选，最长 50 个字符
  "color": "#FCC419",        // 可选，最长 16 个字符
  "status": 2                // 可选，1-进行中，2-已归档
}
```
- **业务规则**:
  - 目标不存在返回 `400`，不属于当前用户返回 `403`。
  - 归档（`status=2`）只影响新流水与新结余转入：历史流水与余额保留，可继续取出，但不能继续存入或转入结余。
- **Response `data`**: `null`

### 8.5 删除心愿目标
- **接口**: `DELETE /vault/goals/{id}`
- **鉴权**: 是（仅允许删除当前用户目标）
- **业务规则**:
  - 该目标下存在任一流水时拒绝删除，返回 `400`（提示先清空流水或改为归档），不会物理级联删除流水。
  - 目标不存在返回 `400`，不属于当前用户返回 `403`。
- **Response `data`**: `null`

### 8.6 新增小金库流水
- **接口**: `POST /vault/records`
- **鉴权**: 是
- **Request Body**:
```json
{
  "goalId": 14,                 // 必填，流水归属目标，必须属于当前用户
  "type": 1,                    // 必填，1-存入，2-取出/心愿兑换
  "sourceTag": "红包回血",       // 必填，必须与 type 匹配的固定枚举
  "amount": 200.00,             // 必填，> 0，最多 2 位小数
  "recordDate": "2026-12-06",   // 必填，YYYY-MM-DD
  "remark": "生日红包"           // 可选，最长 200 字符
}
```
- **业务规则**:
  - `goalId` 缺失或目标不存在返回 `400`；目标不属于当前用户返回 `403`。
  - `type = 1` 的 `sourceTag` 只能为 `兼职奖学金`、`月末结余转入`、`红包回血`、`其他存入`；`type = 2` 只能为 `心愿支取`。
  - 取出金额不得超过**该目标**余额（不是小金库总余额）；已归档目标不能继续存入，但允许取出。
- **Response `data`**:
```json
{
  "id": 37
}
```

### 8.7 删除小金库流水
- **接口**: `DELETE /vault/records/{id}`
- **鉴权**: 是（仅允许删除当前用户名下记录）
- **Response `data`**: `null`

### 8.8 一键转入上月生活费结余
- **接口**: `POST /vault/transfer-surplus`
- **鉴权**: 是
- **Request Body**（可选字段）:
```json
{
  "month": "2026-11",   // 可选，指定要转入结余的月份 YYYY-MM，默认上月
  "goalId": 14          // 可选，转入指定目标；缺省选择该用户第一个进行中的目标
}
```
- **业务规则**:
  - 该月必须早于当前自然月；结余 = `该月生活费额度 - 该月实际支出`，`<= 0` 时返回 `400`。
  - 该月未设置生活费额度时返回 `400`。
  - 指定目标必须属于当前用户；已归档目标不能转入。
  - 同一用户同一月份只能转入一次（`biz_vault_record(user_id, transfer_month)` 唯一约束幂等防重），重复调用返回 `400`，与选中的目标无关。
- **Response `data`**:
```json
{
  "recordId": 38,
  "month": "2026-11",
  "amount": 319.50
}
```

### 8.9 旧版设置心愿目标（Deprecated）
- **接口**: `PUT /vault/goal`
- **状态**: 已废弃，仅为旧客户端兼容保留；前端统一使用 `POST/PUT /vault/goals`。
- **行为**: 更新当前用户第一个目标的 `targetAmount`，并同步 `sys_user.vault_goal`；无目标时自动创建「心愿目标」。
- **Request Body**:
```json
{
  "goalAmount": 3000.00
}
```
- **Response `data`**: `null`

---

## 9. 附录：Spring AI `@Tool` 函数调用契约 (`LedgerAiTools`)

后端在配置 `ChatClient` 时注册以下 4 个 `@Tool` 方法（**必须通过 `UserContext.getCurrentUserId()` 获取当前用户，严禁将 `userId` 暴露为大模型入参**）：

| Tool 方法名 | 触发场景描述 (`@Tool description`) | 入参定义 | 返回值约定 |
| :--- | :--- | :--- | :--- |
| `createLedgerRecord` | 当用户明确表达日常消费记账意图且包含具体金额时调用，将自然语言转换为支出账单入库。 | `categoryName` (String: 必须严格匹配内置 10 个支出分类名之一)<br>`amount` (BigDecimal: 必须大于0)<br>`recordDate` (String: `YYYY-MM-DD`，未提及默认当天)<br>`remark` (String: 消费内容摘要) | 固定写入 `type = 1` 支出，返回入库成功确认信息，同时标记 `recordCreated = true`，通知 SSE 发送 `RECORD_CREATED`。 |
| `depositToVault` | 当用户表示收到兼职收入、奖学金、红包、闲鱼回血等并希望存起来时调用，只存入小金库，不进入日常流水。 | `amount` (BigDecimal: 必须大于0)<br>`sourceTag` (String: `兼职奖学金` / `红包回血` / `其他存入`)<br>`recordDate` (String: `YYYY-MM-DD`，未提及默认当天)<br>`remark` (String: 来源摘要)<br>`goalName` (String, 可选: 目标名称，如「买 iPad」「旅行基金」) | 解析当前用户目标后写入 `biz_vault_record`（`type = 1`，带 `goal_id`）：`goalName` 精确匹配进行中目标则存入该目标；未提供、未匹配或用户还没有目标时，自动使用/创建默认「心愿目标」再存入。返回存入成功信息，同时标记 `vaultUpdated = true`，通知 SSE 发送 `VAULT_UPDATED`。 |
| `queryPeriodSummary` | 当用户询问某段时间（如本周、本月、上个月）花了多少钱、某分类累计消费、生活费剩余或小金库余额时调用。 | `startDate` (String: `YYYY-MM-DD`)<br>`endDate` (String: `YYYY-MM-DD`)<br>`categoryName` (String, 可选: 指定分类名) | 返回该区间总支出、生活费剩余、小金库余额及各分类消费汇总 JSON 字符串。 |
| `queryRecentRecords` | 当用户询问最近几笔消费记录、核对刚刚是否记账成功或查询某关键词历史账单时调用。 | `limit` (Integer: 查询条数，默认 10，最大 20)<br>`keyword` (String, 可选: 备注关键词) | 返回最近匹配的支出账单列表（日期、分类、金额、备注）JSON 字符串。 |

### System Prompt 约束要点
1. 注入当前服务器日期（`Today is {currentDate}`），用于准确推算“昨天”、“前天”、“本周”、“本月”。
2. 明确列出内置 10 个合法支出分类名称，要求模型自动完成语义映射（例如“买奶茶” -> `零食饮料`，“买考研资料” -> `学习资料`）；日常流水禁止写入收入。
3. 用户提到“兼职赚了”“发了奖学金”“收到红包存起来”“闲鱼卖了”等**非生活费收入**时，调用 `depositToVault` 存入小金库，不得调用 `createLedgerRecord`。若用户明确说了目标名称（如“存到旅行基金”），把名称传给可选参数 `goalName`；未提及则留空，由服务端回退到默认目标。
4. **安全兜底**：若用户只说“今天吃午饭了”但未说明金额，禁止调用 `createLedgerRecord` 猜测金额，必须先礼貌追问具体金额。

---

## 10. 管理员控制台模块 (`AdminController`)

> 所有接口仅 `role = 1`（管理员）且 `status = 1` 的账号可访问，其他账号统一返回 `403`。
> **零隐私泄露原则**：管理员接口仅返回脱敏运营指标与匿名聚合占比，严禁返回任何用户的账单明细、备注、具体金额或 AI API Key。

### 10.1 宏观统计与全站八大分类占比
- **接口**: `GET /admin/overview`
- **鉴权**: 是（ADMIN）
- **Response `data`**:
```json
{
  "totalUsers": 128,
  "todayActiveUsers": 23,
  "totalRecords": 4567,
  "aiAdoptedUsers": 37,
  "categoryShares": [
    {
      "categoryName": "餐饮美食",
      "icon": "Utensils",
      "color": "#FF6B6B",
      "percentage": 38.4,
      "recordCount": 1200
    }
  ]
}
```
- **业务规则**:
  - `categoryShares` 固定返回 8 项：餐饮美食、生活日用、交通出行、学习资料、数码娱乐、服饰美妆、社交聚会、医疗健康；将内置 10 项支出分类归并为上述 8 组（零食饮料并入餐饮美食，其他支出并入生活日用）。
  - `percentage` 为全站该组消费金额占比，保留 1 位小数；`recordCount` 为全站该组记账笔数。
  - **不返回任何具体金额**。

### 10.2 分页查询用户运营列表
- **接口**: `GET /admin/users`
- **鉴权**: 是（ADMIN）
- **Query 参数**:
  - `page` (Integer, 默认 `1`)
  - `size` (Integer, 默认 `10`，最大 `100`)
  - `keyword` (String, 可选): 用户名 / 昵称模糊匹配
  - `status` (Integer, 可选): `1`-正常，`0`-禁用；不传为全部
  - `hasAi` (Boolean, 可选): 是否已配置 AI Key
  - `sortBy` (String, 可选): `lastActiveAt`（默认）/ `activeDays` / `streakDays`
  - `sortOrder` (String, 可选): `desc`（默认）/ `asc`
- **Response `data`**:
```json
{
  "total": 128,
  "page": 1,
  "size": 10,
  "list": [
    {
      "id": 1,
      "username": "rainan",
      "nickname": "Rainan",
      "role": 0,
      "status": 1,
      "recordCount": 68,
      "activeDays": 21,
      "streakDays": 6,
      "hasAiConfig": true,
      "hasVaultGoal": true,
      "budgetStatus": "NORMAL",
      "defaultPassword": false,
      "lastActiveAt": "2026-12-03 09:12:00",
      "createdAt": "2026-11-22 10:00:00"
    }
  ]
}
```
- `hasVaultGoal`: 该用户在 `biz_vault_goal` 是否存在任一目标记录（多目标升级后不再读取 `sys_user.vault_goal`）。
- **字段说明**: `budgetStatus` 为当前自然月预算健康态：`NORMAL` 正常 / `OVER` 超支 / `UNSET` 未设置；`lastActiveAt` 可为 `null`。

### 10.3 新增用户
- **接口**: `POST /admin/users`
- **鉴权**: 是（ADMIN）
- **Request Body**:
```json
{
  "username": "test_user",
  "password": "123456", // 必填，6-20 位
  "nickname": "测试账号",
  "role": 0             // 0-普通用户，1-管理员
}
```
- **Response `data`**:
```json
{ "id": 129 }
```

### 10.4 编辑用户
- **接口**: `PUT /admin/users/{id}`
- **鉴权**: 是（ADMIN）
- **Request Body**:
```json
{
  "nickname": "新的昵称",
  "role": 0
}
```
- **业务规则**: 不允许取消当前登录管理员的角色（`role = 1`）。
- **Response `data`**: `null`

### 10.5 删除用户
- **接口**: `DELETE /admin/users/{id}`
- **鉴权**: 是（ADMIN）
- **业务规则**:
  - 同步删除该用户的账单（含回收站及凭证文件）、自定义分类、定向通知、预算、小金库、固定支出模板、AI 配置与诊断报告。
  - 不允许删除当前登录账号；至少保留一个管理员账号。
- **Response `data`**: `null`

### 10.6 启用 / 禁用账号
- **接口**: `PATCH /admin/users/{id}/status`
- **鉴权**: 是（ADMIN）
- **Request Body**:
```json
{ "status": 0 } // 1-启用，0-禁用
```
- **业务规则**: 不允许禁用当前登录账号；禁用后该账号无法登录。
- **Response `data`**: `null`

### 10.7 一键重置密码
- **接口**: `POST /admin/users/{id}/reset-password`
- **鉴权**: 是（ADMIN）
- **业务规则**: 将目标用户密码重置为 `123456`。
- **Response `data`**: `null`

### 10.8 默认管理员账号
- 后端启动时若不存在 `admin` 账号，自动创建 `admin / 123456` 并赋予管理员角色（`role = 1`）；已存在同名账号时仅补齐管理员角色，不覆盖已修改的密码。

### 10.9 获取全站默认 AI 模型配置
- **接口**: `GET /admin/ai-default`
- **鉴权**: 是（ADMIN）
- **业务逻辑**: 返回管理员维护的全站默认 AI 配置，`apiKey` 脱敏返回；未配置时 `enabled = false`、`hasApiKey = false`。
- **Response `data`**:
```json
{
  "enabled": true,
  "baseUrl": "https://magpie.icgy.me/v1",
  "apiKey": "cgy****3...",
  "hasApiKey": true,
  "modelName": "gpt-4o-mini"
}
```

### 10.10 保存全站默认 AI 模型配置
- **接口**: `PUT /admin/ai-default`
- **鉴权**: 是（ADMIN）
- **Request Body**:
```json
{
  "enabled": true,
  "baseUrl": "https://magpie.icgy.me/v1",
  "apiKey": "cgy123...",
  "modelName": "gpt-4o-mini"
}
```
- **业务规则**:
  - `enabled = true` 时校验 `baseUrl`、`apiKey`、`modelName` 必填，并执行 `AiUrlUtils` SSRF 校验；`apiKey` 包含 `****` 且同源时沿用已保存密钥，加密落库（`enc:v1:...`）。
  - `enabled = false` 时停用全站默认兜底（保留或更新已填字段）。
- **Response `data`**: `null`

### 10.11 拉取全站默认 AI 可用模型列表
- **接口**: `POST /admin/ai-default/models`
- **鉴权**: 是（ADMIN）
- **Request Body**: `{ "baseUrl": "...", "apiKey": "..." }`（`apiKey` 包含 `****` 且同源时复用已保存的系统默认密钥）
- **Response `data`**: 模型 ID 升序字符串数组。

### 10.12 管理员定向发送用户通知
- **接口**: `POST /admin/users/{id}/notice`
- **鉴权**: 是（ADMIN）
- **Request Body**: `{ "content": "请尽快修改默认密码" }`（1-500 字符）
- **Response `data`**: `null`

### 10.13 获取当前用户未读管理员通知
- **接口**: `GET /user/notices/unread`
- **鉴权**: 是
- **Response `data`**: `[{ "id": 1, "content": "...", "createdAt": "2026-12-12 22:00:00" }]`

### 10.14 确认已读当前用户全部未读通知
- **接口**: `POST /user/notices/ack`
- **鉴权**: 是
- **Response `data`**: `null`

### 10.15 获取当前用户历史通知列表
- **接口**: `GET /user/notices`
- **鉴权**: 是
- **Response `data`**: `[{ "id": 1, "content": "...", "isRead": 1, "createdAt": "2026-12-12 22:00:00" }]`

### 10.16 删除当前用户的单条历史通知
- **接口**: `DELETE /user/notices/{id}`
- **鉴权**: 是
- **Response `data`**: `null`

### 10.17 查询系统分类列表（管理员）
- **接口**: `GET /admin/categories`
- **鉴权**: 是（ADMIN）
- **Query 参数**: `type` (Integer, 可选，`1`-支出，`2`-收入；不传返回全部系统分类)
- **Response `data`**: `CategoryVO[]`（仅包含 `user_id IS NULL` 的系统分类，按 `type ASC, is_system DESC, sort_order ASC, id ASC` 排序）。

### 10.18 新增系统分类（管理员）
- **接口**: `POST /admin/categories`
- **鉴权**: 是（ADMIN）
- **Request Body**: 同 `2.2 新增当前用户自定义分类`（写入 `user_id = NULL, is_system = 0`，校验系统分类内同 `type` 不重名）
- **Response `data`**: `{ "id": 14 }`

### 10.19 修改系统分类（管理员）
- **接口**: `PUT /admin/categories/{id}`
- **鉴权**: 是（ADMIN）
- **Request Body**: 同 `2.2`（支持修改名称、图标、颜色、排序；核心内置分类 `is_system = 1` 或已被引用的分类不可修改 `type`；不可修改用户自定义分类）
- **Response `data`**: `null`

### 10.20 删除系统分类（管理员）
- **接口**: `DELETE /admin/categories/{id}`
- **鉴权**: 是（ADMIN）
- **业务规则**: 核心内置分类（`is_system = 1`）禁止删除；已被任意账单（含回收站）或固定支出模板引用的分类禁止删除；不可删除用户自定义分类。
- **Response `data`**: `null`
