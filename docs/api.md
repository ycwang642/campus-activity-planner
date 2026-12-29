# 校园活动发现与个人计划平台 API 调用说明

本文说明接口的调用方式、参数与响应约束、业务判定规则和前端调用流程。

接口覆盖当前功能清单中的学生端和管理端基本功能，以及标注为扩展的 10 项学生端功能。学生端通过列表和详情接口查询已发布活动，管理员通过同一登录接口进入管理端，使用管理端接口维护草稿、已发布和下架活动。学院和活动类别均可独立作为活动列表的展示维度。报名截止时间和名额上限通过活动数据配置。表结构和写入约束见[数据库文档](database.md)。

## 接口约定

- **接口路径** 接口路径以 `/api` 开头。开发时由前端开发服务器转发到后端，浏览器以同源方式调用。
- **JSON 请求体** 接收 JSON 请求体的接口要求正文是 UTF-8 编码的 JSON 对象。正文非空但 `Content-Type` 缺失、媒体类型并非 `application/json` 或明确指定了非 UTF-8 字符集时，返回 `415 UNSUPPORTED_MEDIA_TYPE`。正文缺失、无法解析、顶层并非对象或存在重复字段时，返回 `400 INVALID_ARGUMENT`。
- **空请求体** 标明无请求体的接口要求正文为空。发送 `{}`、`null` 或其他非空正文时，返回 `400 INVALID_ARGUMENT`。
- **参数与字段** 路径、查询参数名和 JSON 字段名按本文中的大小写匹配。查询参数用 UTF-8 URL 编码，每个参数最多出现一次。未知或重复查询参数、未知 JSON 字段返回 `400 INVALID_ARGUMENT`。请求字段是否可省略、可为 `null` 或可为空字符串，以对应字段的说明为准。
- **用户和活动 ID** JSON 中的用户 ID 和活动 ID 都是 1～4294967295 的整数。路径中的 `activityId` 必须提供，使用 ASCII 十进制数字，允许前导零，解析后的范围与 JSON ID 相同。非法 ID 返回 `400 INVALID_ARGUMENT`。ID 合法但活动不存在时返回 `404 ACTIVITY_NOT_FOUND`。
- **字符串处理** 字符长度按 Unicode 码点计数。要求去掉首尾空白的字段按 Java `String.strip()` 处理后再校验。密码保留原值及首尾空白。
- **响应格式** 有正文的响应使用 `application/json`。响应对象包含本文列出的全部字段，可为 `null` 的字段也会返回，字段范围以对应对象的定义为准。数组没有匹配记录时返回 `[]`。每个响应都返回 `Cache-Control: no-store`。`204` 无响应体，前端按状态码处理。

- 参数表的「可省略」指可以不传该参数或字段。「可为空字符串」和「可为 null」分别对应传入空字符串和 JSON 的 `null`。`—` 表示没有设置该列所述的值或规则，或该项不适用。

### 登录、身份与错误优先级

- **会话认证** 获取 CSRF 令牌、注册和登录可以在未登录时调用。注册和登录仍须随请求携带获取令牌时的 `JSESSIONID`，其 Cookie 值为非空字符串，并提交同一会话的 CSRF 令牌。学生端操作需要已认证的服务端会话，查询和写入使用会话中的学生 ID。管理端操作需要已认证的服务端会话，且会话角色必须为 `ADMIN`。
- **角色与访问范围** 用户角色只有 `STUDENT` 和 `ADMIN`。公开注册创建的账号固定为 `STUDENT`，请求不能指定角色。`STUDENT` 不能访问管理端接口。管理员登录后可以访问管理端接口，个人资料响应返回当前角色。学生端活动列表和普通详情只展示发布状态为 `PUBLISHED` 的活动。
- **CSRF 令牌** `POST`、`PUT` 和 `DELETE` 请求通过 `X-CSRF-TOKEN` 请求头原样发送当前会话的令牌，值为非空字符串。首次写请求前、成功登录或退出后，调用 `GET /api/auth/csrf` 获取令牌。浏览器通过同源 Cookie 携带 `JSESSIONID`。
- **错误判断顺序** 公共错误判断按顺序执行。先检查需登录操作的会话身份，再检查接口要求的会话角色，随后检查写请求的 CSRF 令牌，再检查请求体媒体类型和格式，最后校验参数与字段。通过公共检查后，服务端才查询目标资源并判断业务规则。
- **认证错误处理** `401 AUTH_REQUIRED` 表示会话缺失或失效，前端引导用户重新登录。`403 CSRF_FAILED` 表示请求在写入前被拒绝，前端可以获取新令牌后重新提交。各错误码的响应结构见[错误码与错误对象](#错误码与错误对象)。

### 时间与数据一致性

- **时间格式与时区** 时间戳用秒精度的 UTC 字符串表示，格式为 `YYYY-MM-DDTHH:mm:ssZ`，例如 `2026-12-24T06:00:00Z`。日历日期用 `YYYY-MM-DD` 格式的有效公历日期，按项目时区 `Asia/Shanghai` 理解。
- **取时与数据一致性** 读取操作在开始时取得服务端当前时间。一次响应的活动时段、截止状态、人数和个人标志基于同一次时间取值和同一份已提交数据视图。报名和取消在取得所需锁之后取时间，响应反映事务内确认并成功提交的结果。
- **列表返回范围** 列表按各接口约定的顺序返回，前端可直接按响应顺序渲染。最近浏览固定取排序后的前 20 项，其余列表返回全部匹配记录。

## 账号与个人资料

### 账号字段

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `username` | 字符串 | 否 | 否 | 去掉首尾空白后 3～32 个字符 | 去掉首尾空白后，整个值必须匹配 `[A-Za-z0-9_]{3,32}`。 | 匹配后将 ASCII 大写字母转为小写。存储、唯一性检查和登录查询均使用规范化后的账号。`" Demo_Student "` 和 `"demo_student"` 对应同一账号。 |
| `password` | 字符串 | 否 | 否 | 8～64 个 Unicode 码点 | — | 按原值校验，保留首尾空白。 |
| `displayName` | 字符串 | 否 | 否 | 去掉首尾空白后 1～50 个 Unicode 码点 | — | 用户昵称。 |

### `GET /api/auth/csrf` 获取当前会话的令牌

- **调用** 可在未登录时调用。无查询参数和请求体。
- **成功响应** `200` 返回包含 `token` 的对象，其值为非空字符串。服务端按需建立会话，建立时通过 `Set-Cookie` 设置 `JSESSIONID`。
- **失败响应** `400 INVALID_ARGUMENT`、`500 INTERNAL_ERROR`。

### `POST /api/auth/register` 注册账号

- **调用** 携带获取令牌时的会话 Cookie 和 `X-CSRF-TOKEN`。会话可以尚未登录。无查询参数。
- **请求体** JSON 对象必须含 `username`、`password` 和 `displayName`，取值见[账号字段](#账号字段)。请求不能包含 `role` 或其他未定义字段。
- **成功响应** `201` 返回新账号的[个人资料](#个人资料响应)，其中 `bio` 为 `null`、`role` 为 `STUDENT`。注册保持调用前的登录状态，未登录调用者注册成功后需另行登录。
- **账号冲突** 规范化后的账号已存在，或者并发请求先创建了同一账号时，返回 `409 USERNAME_TAKEN`。
- **失败响应** `400 INVALID_ARGUMENT`、`403 CSRF_FAILED`、`409 USERNAME_TAKEN`、`415 UNSUPPORTED_MEDIA_TYPE`、`500 INTERNAL_ERROR`。

### `POST /api/auth/login` 登录

- **调用** 携带获取令牌时的会话 Cookie 和 `X-CSRF-TOKEN`。会话可以尚未登录。无查询参数。
- **请求体** JSON 对象必须含 `username` 和 `password`，取值见[账号字段](#账号字段)。
- **成功响应** `200` 返回所登录账号的[个人资料](#个人资料响应)。服务端将会话身份设为该账号及其角色，通过 `Set-Cookie` 更新 `JSESSIONID`，并使旧 CSRF 令牌失效。`STUDENT` 和 `ADMIN` 账号均使用此接口登录，后续接口按会话角色检查权限。
- **凭据校验** 请求格式合法时，找不到账号和密码不匹配均返回 `401 INVALID_CREDENTIALS`。登录失败时保留调用前的登录状态。
- **失败响应** `400 INVALID_ARGUMENT`、`401 INVALID_CREDENTIALS`、`403 CSRF_FAILED`、`415 UNSUPPORTED_MEDIA_TYPE`、`500 INTERNAL_ERROR`。

### `POST /api/auth/logout` 退出登录

- **调用** 需要已认证会话和 `X-CSRF-TOKEN`。无查询参数和请求体。
- **成功响应** `204`，无正文。服务端销毁当前会话。同一会话再次退出时返回 `401 AUTH_REQUIRED`。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 CSRF_FAILED`、`500 INTERNAL_ERROR`。

### `GET /api/me/profile` 读取个人资料

- **调用** 需要已认证会话。无查询参数和请求体。
- **成功响应** `200` 返回当前用户的[个人资料](#个人资料响应)。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`500 INTERNAL_ERROR`。

### `PUT /api/me/profile` 保存个人资料

- **调用** 需要已认证会话和 `X-CSRF-TOKEN`。无查询参数。
- **请求体** JSON 对象必须同时含 `displayName` 和 `bio`。省略字段会返回 `400 INVALID_ARGUMENT`。
- **成功响应** `200` 返回保存后的[个人资料](#个人资料响应)。一次保存同时更新昵称和简介，相同请求重复提交时保存的字段值相同。刷新页面时可以重新读取资料。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 CSRF_FAILED`、`415 UNSUPPORTED_MEDIA_TYPE`、`500 INTERNAL_ERROR`。

**请求字段**

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `displayName` | 字符串 | 否 | 否 | 去掉首尾空白后 1～50 个字符 | — | 保存后的昵称。 |
| `bio` | 字符串 | 否 | 是 | 去掉首尾空白后最多 200 个字符 | — | 传 `null` 或去掉首尾空白后为空时清空简介。 |

下列请求保存昵称并清空简介。

~~~json
{
  "displayName": "小林",
  "bio": null
}
~~~

## 活动发现

### `GET /api/activities` 查询活动列表

- **调用** 需要已认证会话。无请求体。
- **查询参数** 以下参数均可省略。按学院展示可单独传 `college`，按活动类别展示可单独传 `category`。同时提供多个筛选条件时取交集。
- **成功响应** `200` 只返回 `publicationStatus = PUBLISHED` 的活动。返回下表所列的对象，`categories` 和 `colleges` 都从全部已发布活动生成，不受本次筛选条件影响。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`500 INTERNAL_ERROR`。

**查询参数**

| 参数 | 类型 | 可省略 | 可为空字符串 | 默认值 | 取值与格式 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `keyword` | 字符串 | 是 | 是 | — | 去掉首尾空白后最多 100 个字符 | 省略或去掉首尾空白后为空时不限制名称。 |
| `category` | 字符串 | 是 | 是 | — | 去掉首尾空白后最多 32 个字符 | 省略或去掉首尾空白后为空时不限制类别。 |
| `college` | 字符串 | 是 | 是 | — | 去掉首尾空白后最多 100 个字符 | 省略或去掉首尾空白后为空时不限制学院。 |
| `status` | 字符串 | 是 | 否 | — | `UPCOMING`、`ONGOING`、`ENDED` | 省略时包含全部时段。 |
| `sort` | 字符串 | 是 | 否 | `start_asc` | `start_asc`、`start_desc`、`popular_desc` | 依次对应开始时间升序、开始时间降序、有效报名人数降序。 |
| `fitSchedule` | 字符串 | 是 | 否 | `false` | `true`、`false` | 为 `true` 时启用合适时间筛选。 |

**响应字段**

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `items` | 数组 | 否 | 否 | — | 元素为[活动摘要](#活动摘要)。 | 匹配筛选条件的活动。 |
| `categories` | 数组 | 否 | 否 | 每个值为 1～32 个字符 | 元素为字符串。 | 全部活动的类别选项。 |
| `colleges` | 数组 | 否 | 否 | 每个值为 1～100 个字符 | 元素为字符串。 | 全部活动的学院选项。 |

### `GET /api/activities/{activityId}` 查询活动详情

- **调用** 需要已认证会话，必须在路径中提供 `activityId`。无查询参数和请求体。
- **成功响应** `200` 返回[活动详情](#活动详情)。目标活动必须处于 `PUBLISHED` 状态，前端在详情加载成功后调用记录浏览接口。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`404 ACTIVITY_NOT_FOUND`、`500 INTERNAL_ERROR`。

### 活动时段与报名状态

活动的时段为 `[startAt, endAt)`，开始时间早于结束时间。按服务端取得的当前时间 `now` 判断时段状态。发布状态使用独立字段 `publicationStatus`，不参与 `UPCOMING`、`ONGOING` 和 `ENDED` 的判断。

| 条件 | 活动状态 |
| --- | --- |
| `now < startAt` | `UPCOMING` |
| `startAt <= now < endAt` | `ONGOING` |
| `endAt <= now` | `ENDED` |

`registered` 与 `favorited` 分别反映当前学生的报名关系和收藏关系。`registrationCount` 统计该活动尚未取消的报名，`registered` 为 `true` 时人数至少为 1。有效截止时间取活动配置的截止时间，未配置时取 `startAt`。服务端按响应所依据的已提交状态计算人数和名额。有限名额的 `remainingCapacity` 为 `capacity - registrationCount`，不限名额时为 `null`。

学生端发现列表、普通详情、最近浏览列表和收藏列表不返回草稿或下架活动。新增浏览、收藏、报名和冲突查询只接受 `PUBLISHED` 活动。下架不会删除已有报名，`GET /api/me/activities` 和近期提示会返回当前用户已报名的隐藏活动及其 `publicationStatus`，页面显示隐藏状态并保留取消报名操作，不进入普通详情。收藏和最近浏览关系也保留在数据库中，但隐藏活动不再出现在学生端的发现、最近浏览和收藏列表中。

| 条件，按顺序检查 | registrationOpen | registrationClosedReason |
| --- | --- | --- |
| `now >= registrationDeadline` | `false` | `REGISTRATION_CLOSED` |
| 截止前，且 `remainingCapacity = 0` | `false` | `REGISTRATION_FULL` |
| 截止前，且不限名额或仍有名额 | `true` | `null` |

报名开放状态描述活动整体是否接受新增报名。已有报名的学生仍可取消。

### 搜索、筛选与排序

- **名称、类别与学院匹配** 所有筛选条件取交集。`keyword` 对活动名称做整段包含匹配，`%`、`_` 和反斜杠都按字面字符匹配。`category` 和 `college` 分别按完整类别名称和完整学院名称匹配。三个字段均采用数据库的 `utf8mb4_unicode_ci` 排序规则，英文字母大小写不影响匹配。所选类别或学院不存在时，`items` 为空数组。
- **合适时间筛选** `fitSchedule=true` 时只保留当前学生尚未报名、活动仍接受新增报名且与其已报名活动均无冲突的活动，复用下文的[时间冲突规则](#时间冲突)。
- **排序** 按开始时间升序或降序时，开始时间相同的活动按 `id` 升序。热门排序先按 `registrationCount` 降序，再按 `startAt`、`id` 升序。
- **类别与学院列表** `categories` 和 `colleges` 都来自全部活动。类别名和学院名在写入数据库前去掉首尾空白，分别按 `utf8mb4_unicode_ci` 排序规则分组。每组使用活动 ID 最小的记录中的名称作为显示值，再按同一排序规则升序排列。活动库为空时两者都为 `[]`。

## 最近浏览与收藏

### `POST /api/me/recent-activities/{activityId}` 记录浏览

- **调用** 需要已认证会话和 `X-CSRF-TOKEN`，必须在路径中提供 `activityId`。无查询参数和请求体。
- **成功响应** `204`，无正文。每位学生对同一活动只保留一条记录，`lastViewedAt` 取已有时间和本次服务端时间中的较晚值。写入失败时，学生仍可查看已加载的详情。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 CSRF_FAILED`、`404 ACTIVITY_NOT_FOUND`、`500 INTERNAL_ERROR`。

### `GET /api/me/recent-activities` 查看最近浏览

- **调用** 需要已认证会话。无查询参数和请求体。
- **成功响应** `200` 返回包含 `items` 的对象。`items` 是最多 20 项的[最近浏览活动](#最近浏览活动)数组，按 `lastViewedAt` 降序、活动 `id` 升序排列。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`500 INTERNAL_ERROR`。

### `PUT /api/me/favorite-activities/{activityId}` 收藏活动

- **调用** 需要已认证会话和 `X-CSRF-TOKEN`，必须在路径中提供 `activityId`。无查询参数和请求体。
- **成功响应** `200` 返回[收藏操作结果](#收藏操作结果)，`favorited` 为 `true`。首次收藏建立关系，重复收藏保留原关系和收藏时间。收藏操作只改收藏关系。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 CSRF_FAILED`、`404 ACTIVITY_NOT_FOUND`、`500 INTERNAL_ERROR`。

### `DELETE /api/me/favorite-activities/{activityId}` 取消收藏

- **调用** 需要已认证会话和 `X-CSRF-TOKEN`，必须在路径中提供 `activityId`。无查询参数和请求体。
- **成功响应** `200` 返回[收藏操作结果](#收藏操作结果)，`favorited` 为 `false`。取消收藏时删除关系，目标活动存在且收藏关系已不存在时也返回成功。取消收藏只改收藏关系。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 CSRF_FAILED`、`404 ACTIVITY_NOT_FOUND`、`500 INTERNAL_ERROR`。

### `GET /api/me/favorite-activities` 查看我的收藏

- **调用** 需要已认证会话。无查询参数和请求体。
- **成功响应** `200` 返回包含 `items` 的对象。`items` 是[活动摘要](#活动摘要)数组，每项的 `favorited` 为 `true`，按收藏时间降序、活动 `id` 升序排列。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`500 INTERNAL_ERROR`。

## 报名与取消

### `GET /api/activities/{activityId}/conflicts` 查询报名时间冲突

- **调用** 需要已认证会话，必须在路径中提供 `activityId`。无查询参数和请求体。
- **成功响应** `200` 返回包含 `conflicts` 的对象。`conflicts` 是[冲突活动](#冲突活动)数组，无冲突时为 `[]`。匹配和排列方式见[时间冲突](#时间冲突)。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`404 ACTIVITY_NOT_FOUND`、`500 INTERNAL_ERROR`。

### `PUT /api/me/activities/{activityId}` 报名活动

- **调用** 需要已认证会话和 `X-CSRF-TOKEN`，必须在路径中提供 `activityId`。无请求体。
- **成功响应** `200` 返回[报名操作结果](#报名操作结果)，`registered` 为 `true`。判断顺序见[报名判定顺序](#报名判定顺序)。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 CSRF_FAILED`、`404 ACTIVITY_NOT_FOUND`、`409 REGISTRATION_CLOSED`、`409 REGISTRATION_FULL`、`409 SCHEDULE_CONFLICT`、`500 INTERNAL_ERROR`。

**查询参数**

| 参数 | 类型 | 可省略 | 可为空字符串 | 默认值 | 取值与格式 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `allowConflict` | 字符串 | 是 | 否 | `false` | `true`、`false` | 为 `true` 时接受提交校验时存在的时间冲突。截止和名额限制照常应用。 |

### `DELETE /api/me/activities/{activityId}` 取消报名

- **调用** 需要已认证会话和 `X-CSRF-TOKEN`，必须在路径中提供 `activityId`。无查询参数和请求体。
- **成功响应** `200` 返回[报名操作结果](#报名操作结果)，`registered` 为 `false`。关系删除和并发处理见[取消报名与并发](#取消报名与并发)。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 CSRF_FAILED`、`404 ACTIVITY_NOT_FOUND`、`500 INTERNAL_ERROR`。

### 时间冲突

只比较当前学生已报名的活动，排除目标活动本身。以下两个条件同时成立才算冲突。

| 左侧时间 | 比较符 | 右侧时间 |
| --- | --- | --- |
| `target.startAt` | `<` | `enrolled.endAt` |
| `enrolled.startAt` | `<` | `target.endAt` |

两场活动首尾相接时视为无冲突。多个冲突活动按 `startAt`、`id` 升序排列。冲突查询用于提示，报名写入时按同一规则重新判断。学生可以查看冲突活动、取消原报名或确认继续报名。确认继续时，前端传 `allowConflict=true`，表示接受提交校验时存在的时间冲突。

### 报名判定顺序

`PUT /api/me/activities/{activityId}` 通过公共检查后按下表顺序执行，命中即结束判定。新增报名、计算结果和提交使用同一个[报名事务](database.md#报名事务与并发)。

| 顺序 | 条件 | HTTP 状态 | 业务错误码 | 处理结果 |
| --- | --- | --- | --- | --- |
| 1 | 活动不存在 | `404` | `ACTIVITY_NOT_FOUND` | — |
| 2 | 当前学生已报名 | `200` | — | 返回报名操作结果，保留原报名记录和报名时间。 |
| 3 | 已到有效截止时间 | `409` | `REGISTRATION_CLOSED` | — |
| 4 | 有限名额用完 | `409` | `REGISTRATION_FULL` | — |
| 5 | 存在时间冲突，且 `allowConflict=false` | `409` | `SCHEDULE_CONFLICT` | 返回 `details.conflicts`。 |
| 6 | 通过以上检查 | `200` | — | 新增一条报名关系，提交后返回报名操作结果。 |

拒绝新增报名时，原报名关系保持原状。`allowConflict=true` 只跳过第 5 项。

### 取消报名与并发

活动详情和「我的活动」使用同一个取消报名接口。目标活动存在时，删除当前学生的报名，有限名额活动由此释放一个名额。报名关系已不存在时也返回成功。截止、满员及时间冲突均不限制取消。

同一用户的报名变更和同一活动的名额变更按[数据库事务约定](database.md#报名事务与并发)串行处理。多人同时竞争最后一个名额时，最多一人成功新增。同一学生对同一活动并行报名和取消时，最终状态由最后成功提交的操作决定。各响应反映各自事务的结果，前端重新查询取得最终状态。

## 个人活动计划

### `GET /api/me/activities` 查询已报名活动

- **调用** 需要已认证会话。无请求体。
- **查询参数** 各筛选条件取交集。`from` 和 `to` 必须同时省略或同时提供，并满足 `from < to`。
- **日期范围** 提供日期时，将项目时区内两日零点转换为 UTC，按左闭右开的区间筛选活动开始时间。例如 `from=2026-12-01&to=2027-01-01` 包含当地时间 12 月 1 日零点开始的活动，排除当地时间 1 月 1 日零点开始的活动。日期无效、范围无效或只传一项时返回 `400 INVALID_ARGUMENT`。
- **成功响应** `200` 返回包含 `items` 的对象。`items` 是[活动摘要](#活动摘要)数组，每项的 `registered` 为 `true`。已结束且未取消报名的活动，在符合筛选条件时也会返回。结果按 `startAt`、`id` 升序，页面可按 `status` 分组。日历按当地开始日期展示活动。`DRAFT` 和 `UNPUBLISHED` 活动显示发布状态，不进入普通详情。「我的活动」没有记录时显示空状态和返回活动首页的入口。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`500 INTERNAL_ERROR`。

**查询参数**

| 参数 | 类型 | 可省略 | 可为空字符串 | 默认值 | 取值与格式 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `status` | 字符串 | 是 | 否 | — | `UPCOMING`、`ONGOING`、`ENDED` | 省略时包含全部时段。 |
| `from` | 字符串 | 是 | 否 | — | `YYYY-MM-DD` 格式的有效公历日期 | 筛选范围的起始日期，与 `to` 同时提供或省略。 |
| `to` | 字符串 | 是 | 否 | — | `YYYY-MM-DD` 格式的有效公历日期 | 筛选范围的结束日期，与 `from` 同时提供或省略。 |

### `GET /api/me/activity-reminders` 查询近期活动提示

- **调用** 需要已认证会话。无查询参数和请求体。
- **成功响应** `200` 返回包含 `today` 和 `tomorrow` 的对象。两者均为[活动摘要](#活动摘要)数组，每项的 `registered` 为 `true`。服务端按项目时区取今天和明天，只返回 `startAt > now` 的已报名活动，按当地开始日期归组。各组按 `startAt`、`id` 升序，页面展示活动名称、时间和地点。隐藏活动根据 `publicationStatus` 显示状态，不进入普通详情。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`500 INTERNAL_ERROR`。

## 管理端

管理端接口使用与学生端相同的会话和 CSRF 机制。除登录、获取令牌和注册外，管理端接口都需要已认证会话，且会话中的角色必须为 `ADMIN`。学生角色调用管理端接口时返回 `403 ADMIN_REQUIRED`。管理端列表包含草稿、已发布和下架活动，学生端活动列表只包含已发布活动。

### 管理端活动字段

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 整数 | 否 | 否 | 1～4294967295 | — | 活动 ID。只出现在响应中。 |
| `title` | 字符串 | 否 | 否 | 1～100 个字符 | — | 活动名称。 |
| `college` | 字符串 | 否 | 否 | 去掉首尾空白后 1～100 个字符 | — | 所属学院的完整名称。 |
| `category` | 字符串 | 否 | 否 | 去掉首尾空白后 1～32 个字符 | — | 活动类别。 |
| `imageUrl` | 字符串 | 否 | 否 | 1～255 个字符 | 有效的 URI 引用 | 图片地址约束与[活动摘要](#活动摘要)相同。 |
| `startAt` | 字符串 | 否 | 否 | — | 秒精度 UTC 时间 | 活动开始时间。 |
| `endAt` | 字符串 | 否 | 否 | — | 秒精度 UTC 时间 | 必须晚于 `startAt`。 |
| `location` | 字符串 | 否 | 否 | 去掉首尾空白后 1～100 个字符 | — | 活动地点。 |
| `description` | 字符串 | 否 | 否 | UTF-8 编码后最多 65,535 字节 | — | 活动简介，按纯文本保存。 |
| `organizer` | 字符串 | 否 | 否 | 去掉首尾空白后 1～100 个字符 | — | 主办方名称。 |
| `registrationDeadline` | 字符串 | 否 | 是 | 不晚于 `startAt` | 秒精度 UTC 时间 | `null` 表示使用 `startAt` 作为有效截止时间。 |
| `capacity` | 整数 | 否 | 是 | 1～4294967295 | — | `null` 表示不限名额。修改为有限名额时不得小于当前有效报名人数。 |
| `publicationStatus` | 字符串 | 否 | 否 | — | `DRAFT`、`PUBLISHED`、`UNPUBLISHED` | 活动发布状态。新建接口固定保存为 `DRAFT`，状态接口负责修改该字段。 |
| `registrationCount` | 整数 | 否 | 否 | 大于或等于 0 | — | 只出现在管理端活动响应中，表示当前有效报名关系数量。 |

活动内容的新建和编辑请求只允许发送 `title`、`college`、`category`、`imageUrl`、`startAt`、`endAt`、`location`、`description`、`organizer`、`registrationDeadline` 和 `capacity`。这两类请求不能发送 `id`、`publicationStatus` 或 `registrationCount`，未知字段按公共约定返回 `400 INVALID_ARGUMENT`。发布状态接口单独接收 `publicationStatus`。

### `GET /api/admin/activities` 查询管理端活动列表

- **调用** 需要 `ADMIN` 会话。无请求体和 CSRF 令牌要求。
- **查询参数** 以下参数均可省略。多个筛选条件取交集。`startFrom` 和 `startTo` 分别为开始时间的下界和上界，使用左闭右开的 UTC 时间范围；只提供其中一项时只应用对应边界，同时提供时必须满足 `startFrom < startTo`。
- **成功响应** `200` 返回包含 `items` 的对象。`items` 是管理端活动字段数组，按 `startAt` 升序、`id` 升序排列。列表返回全部匹配活动，不分页。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 ADMIN_REQUIRED`、`500 INTERNAL_ERROR`。

| 参数 | 类型 | 可省略 | 可为空字符串 | 默认值 | 取值与格式 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `keyword` | 字符串 | 是 | 是 | — | 去掉首尾空白后最多 100 个字符 | 对活动名称做包含匹配。为空时不限制名称。 |
| `college` | 字符串 | 是 | 是 | — | 去掉首尾空白后最多 100 个字符 | 按完整学院名称匹配。为空时不限制学院。 |
| `category` | 字符串 | 是 | 是 | — | 去掉首尾空白后最多 32 个字符 | 按完整类别名称匹配。为空时不限制类别。 |
| `startFrom` | 字符串 | 是 | 否 | — | 秒精度 UTC 时间 | 开始时间下界，包含等于边界的活动。 |
| `startTo` | 字符串 | 是 | 否 | — | 秒精度 UTC 时间 | 开始时间上界，不包含等于边界的活动。 |
| `publicationStatus` | 字符串 | 是 | 否 | — | `DRAFT`、`PUBLISHED`、`UNPUBLISHED` | 按发布状态精确筛选。 |

### `POST /api/admin/activities` 新建活动

- **调用** 需要 `ADMIN` 会话和 `X-CSRF-TOKEN`。无查询参数。
- **请求体** JSON 对象必须包含[管理端活动字段](#管理端活动字段)中除 `id`、`publicationStatus` 和 `registrationCount` 之外的全部字段。`registrationDeadline` 和 `capacity` 可以传 `null`，不能省略。
- **成功响应** `201` 返回新建的管理端活动对象。新活动的 `publicationStatus` 固定为 `DRAFT`，`registrationCount` 为 `0`。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 ADMIN_REQUIRED`、`403 CSRF_FAILED`、`415 UNSUPPORTED_MEDIA_TYPE`、`500 INTERNAL_ERROR`。

### `PUT /api/admin/activities/{activityId}` 编辑活动

- **调用** 需要 `ADMIN` 会话和 `X-CSRF-TOKEN`，必须在路径中提供 `activityId`。无查询参数。
- **请求体** 字段和必填约束与新建接口相同。
- **成功响应** `200` 返回保存后的管理端活动对象。已有报名、收藏和最近浏览关系保持不变。
- **容量约束** 当前有效报名人数大于新的有限名额时返回 `409 CAPACITY_BELOW_REGISTRATIONS`，活动资料不变。时间和报名截止时间仍须满足 `endAt > startAt`、`registrationDeadline <= startAt`。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 ADMIN_REQUIRED`、`403 CSRF_FAILED`、`404 ACTIVITY_NOT_FOUND`、`409 CAPACITY_BELOW_REGISTRATIONS`、`415 UNSUPPORTED_MEDIA_TYPE`、`500 INTERNAL_ERROR`。

### `PUT /api/admin/activities/{activityId}/publication-status` 修改发布状态

- **调用** 需要 `ADMIN` 会话和 `X-CSRF-TOKEN`，必须在路径中提供 `activityId`。无其他查询参数。
- **请求体** JSON 对象必须只包含 `publicationStatus`，取值为 `DRAFT`、`PUBLISHED` 或 `UNPUBLISHED`。
- **成功响应** `200` 返回修改后的管理端活动对象。重复设置当前状态也返回成功。
- **状态规则** 学生端只展示 `PUBLISHED`。改为 `DRAFT` 或 `UNPUBLISHED` 时不删除活动、已有报名、收藏或最近浏览关系。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 ADMIN_REQUIRED`、`403 CSRF_FAILED`、`404 ACTIVITY_NOT_FOUND`、`415 UNSUPPORTED_MEDIA_TYPE`、`500 INTERNAL_ERROR`。

### `GET /api/admin/activities/{activityId}/registrations` 查看报名名单

- **调用** 需要 `ADMIN` 会话，必须在路径中提供 `activityId`。无查询参数和请求体。
- **成功响应** `200` 返回报名名单对象。`items` 按 `registeredAt` 升序、`userId` 升序排列，空名单返回 `[]`。
- **失败响应** `400 INVALID_ARGUMENT`、`401 AUTH_REQUIRED`、`403 ADMIN_REQUIRED`、`404 ACTIVITY_NOT_FOUND`、`500 INTERNAL_ERROR`。

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `activityId` | 整数 | 否 | 否 | 1～4294967295 | — | 活动 ID。 |
| `registrationCount` | 整数 | 否 | 否 | 大于或等于 0 | — | `items` 的数量。 |
| `items` | 数组 | 否 | 否 | — | 元素为报名记录对象 | 当前有效报名名单。 |
| `items[].userId` | 整数 | 否 | 否 | 1～4294967295 | — | 报名学生的用户 ID。 |
| `items[].username` | 字符串 | 否 | 否 | 3～32 个字符 | 小写英文字母、数字和下划线 | 报名学生的账号。 |
| `items[].displayName` | 字符串 | 否 | 否 | 1～50 个字符 | — | 报名学生的昵称。 |
| `items[].registeredAt` | 字符串 | 否 | 否 | — | 秒精度 UTC 时间 | 报名时间。 |

### `GET /api/admin/statistics` 查询管理端统计

- **调用** 需要 `ADMIN` 会话。无查询参数和请求体。
- **统计范围** 活动总数包含全部发布状态的活动。报名总数和分组报名数统计当前 `user_activity` 中尚未取消的报名关系，不统计已取消历史。
- **成功响应** `200` 返回统计对象。`byCollege` 和 `byCategory` 按名称使用 `utf8mb4_unicode_ci` 升序排列。
- **失败响应** `401 AUTH_REQUIRED`、`403 ADMIN_REQUIRED`、`500 INTERNAL_ERROR`。

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `activityTotal` | 整数 | 否 | 否 | 大于或等于 0 | — | 全部活动数量。 |
| `registrationTotal` | 整数 | 否 | 否 | 大于或等于 0 | — | 当前有效报名关系数量。 |
| `byCollege` | 数组 | 否 | 否 | — | 元素含 `college`、`activityCount`、`registrationCount` | 按学院汇总。 |
| `byCollege[].college` | 字符串 | 否 | 否 | 1～100 个字符 | — | 学院名称。 |
| `byCollege[].activityCount` | 整数 | 否 | 否 | 大于或等于 0 | — | 该学院的活动数量。 |
| `byCollege[].registrationCount` | 整数 | 否 | 否 | 大于或等于 0 | — | 该学院活动的当前有效报名数量。 |
| `byCategory` | 数组 | 否 | 否 | — | 元素含 `category`、`activityCount`、`registrationCount` | 按类别汇总。 |
| `byCategory[].category` | 字符串 | 否 | 否 | 1～32 个字符 | — | 类别名称。 |
| `byCategory[].activityCount` | 整数 | 否 | 否 | 大于或等于 0 | — | 该类别的活动数量。 |
| `byCategory[].registrationCount` | 整数 | 否 | 否 | 大于或等于 0 | — | 该类别活动的当前有效报名数量。 |

## 公共响应对象

### 个人资料响应

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 整数 | 否 | 否 | 1～4294967295 | — | 用户 ID。 |
| `username` | 字符串 | 否 | 否 | 3～32 个字符 | 仅含小写英文字母、数字和下划线。 | 规范化后的账号。 |
| `displayName` | 字符串 | 否 | 否 | 1～50 个字符 | — | 用户昵称。 |
| `bio` | 字符串 | 否 | 是 | 最多 200 个字符 | — | 未填写时为 `null`。 |
| `role` | 字符串 | 否 | 否 | — | `STUDENT`、`ADMIN` | 当前账号的角色。 |

### 活动摘要

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 整数 | 否 | 否 | 1～4294967295 | — | 活动 ID。 |
| `title` | 字符串 | 否 | 否 | 1～100 个字符 | — | 活动名称。 |
| `category` | 字符串 | 否 | 否 | 1～32 个字符 | — | 活动类别。 |
| `college` | 字符串 | 否 | 否 | 1～100 个字符 | — | 活动所属学院的完整名称。 |
| `imageUrl` | 字符串 | 否 | 否 | 1～255 个字符 | 有效的 URI 引用。以单个 `/` 开头的站点根相对路径，或含有效主机的 HTTP(S) 绝对 URL。 | 只含 ASCII 可见字符，不能含反斜杠。空格和路径中的非 ASCII 字符须用百分号编码。 |
| `startAt` | 字符串 | 否 | 否 | — | 秒精度 UTC 时间 | 活动开始时间。 |
| `endAt` | 字符串 | 否 | 否 | — | 秒精度 UTC 时间 | 活动结束时间，须晚于 `startAt`。 |
| `location` | 字符串 | 否 | 否 | 1～100 个字符 | — | 活动地点。 |
| `publicationStatus` | 字符串 | 否 | 否 | — | `DRAFT`、`PUBLISHED`、`UNPUBLISHED` | 活动发布状态。学生端发现接口只返回 `PUBLISHED`，个人活动和近期提示可能返回当前用户已报名的隐藏活动。 |
| `status` | 字符串 | 否 | 否 | — | `UPCOMING`、`ONGOING`、`ENDED` | 判定见[活动时段与报名状态](#活动时段与报名状态)。 |
| `registered` | 布尔值 | 否 | 否 | — | — | 当前学生是否有有效报名。 |
| `favorited` | 布尔值 | 否 | 否 | — | — | 当前学生是否已收藏。 |
| `registrationDeadline` | 字符串 | 否 | 否 | 不晚于 `startAt` | 秒精度 UTC 时间 | 生效的截止时间，未配置时取 `startAt`。 |
| `capacity` | 整数 | 否 | 是 | 1～4294967295 | — | 不限名额时为 `null`。 |

活动摘要还包含四个[报名开放字段](#报名开放字段)。`capacity` 为 `null` 时 `remainingCapacity` 也为 `null`，`capacity` 为整数时 `remainingCapacity` 为整数。

活动数据写入前须校验图片地址的完整 URI 语法及 HTTP(S) 主机。

### 活动详情

包含[活动摘要](#活动摘要)的全部字段，另含以下字段。

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `description` | 字符串 | 否 | 否 | UTF-8 编码后最多 65,535 字节 | — | 活动简介，前端按纯文本显示。 |
| `organizer` | 字符串 | 否 | 否 | 1～100 个字符 | — | 主办方名称。 |

### 最近浏览活动

包含[活动摘要](#活动摘要)的全部字段，另含以下字段。

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `lastViewedAt` | 字符串 | 否 | 否 | — | 秒精度 UTC 时间 | 最近一次查看该活动的时间。 |

### 报名开放字段

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `registrationCount` | 整数 | 否 | 否 | 大于或等于 0 | — | 统计尚未取消的报名，`registered` 为 `true` 时至少为 1。 |
| `remainingCapacity` | 整数 | 否 | 是 | 0～4294967295 | — | 有限名额时取 `capacity - registrationCount`，不限名额时为 `null`。 |
| `registrationOpen` | 布尔值 | 否 | 否 | — | — | 活动整体是否接受新增报名。 |
| `registrationClosedReason` | 字符串 | 否 | 是 | — | `REGISTRATION_CLOSED`、`REGISTRATION_FULL` | 截止时取 `REGISTRATION_CLOSED`，满员时取 `REGISTRATION_FULL`，开放时取 `null`。 |

开放时 `remainingCapacity` 为正整数或 `null`。原因为 `REGISTRATION_FULL` 时 `remainingCapacity` 为 0。截止时间和满员同时成立时，截止优先。完整判断见[活动时段与报名状态](#活动时段与报名状态)。

### 报名操作结果

包含四个[报名开放字段](#报名开放字段)及下表中的字段。状态和人数反映本次事务提交后的结果。

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `activityId` | 整数 | 否 | 否 | 1～4294967295 | — | 活动 ID。 |
| `registered` | 布尔值 | 否 | 否 | — | — | 报名成功为 `true`，取消成功为 `false`。 |

### 收藏操作结果

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `activityId` | 整数 | 否 | 否 | 1～4294967295 | — | 活动 ID。 |
| `favorited` | 布尔值 | 否 | 否 | — | — | 收藏成功为 `true`，取消收藏成功为 `false`。 |

### 冲突活动

字段类型和约束与[活动摘要](#活动摘要)中对应字段一致。

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 整数 | 否 | 否 | 1～4294967295 | — | 活动 ID。 |
| `title` | 字符串 | 否 | 否 | 1～100 个字符 | — | 活动名称。 |
| `startAt` | 字符串 | 否 | 否 | — | 秒精度 UTC 时间 | 活动开始时间。 |
| `endAt` | 字符串 | 否 | 否 | — | 秒精度 UTC 时间 | 活动结束时间，须晚于 `startAt`。 |

## 页面反馈与数据同步

| 场景 | 前端处理 |
| --- | --- |
| 页面导航与反馈 | Vue Router 连接学生端活动首页、详情、账号页面、「我的活动」和个人中心，以及管理端活动管理、报名名单和统计页面。前端复用活动卡片等组件，提供响应式布局、空列表、字段校验、请求加载及结果反馈。个人计划、日历和近期提示中的隐藏活动显示发布状态，不进入普通详情。 |
| 报名和取消 | 报名和取消收到 `200` 后，用响应更新当前活动的报名关系、报名开放状态及原因、报名人数和剩余名额，并使活动列表、详情、「我的活动」、日历、冲突预览和近期提示的旧数据失效。已打开的相关视图重新查询，之后进入其他相关页面时使用最新读取结果。活动时段 `status`、热门排序、合适时间筛选和名额显示都依据重新查询的结果。 |
| 收藏和浏览记录 | 收藏或取消成功后，用响应更新当前状态，重新查询已打开的收藏列表，之后进入相关页面时读取最新收藏状态。记录浏览成功后，下次打开最近浏览列表时重新查询。 |
| 管理端活动维护 | 新建活动成功后显示草稿，编辑和发布状态变更成功后重新查询管理端列表、活动详情、报名名单和统计。发布状态变为 `PUBLISHED` 后，学生端重新查询即可看到活动；下架或保存草稿后，学生端活动列表不再显示该活动，但已有报名关系保留。 |
| 管理端名单和统计 | 打开报名名单或统计页面时读取当前服务端数据。报名或取消报名后，已打开的管理端名单和统计视图重新查询，数量以服务端聚合结果为准。 |
| 拒绝与结果待核对 | 收到业务拒绝时显示原因并保留已确认状态。写请求超时、连接中断或返回 `500` 时，前端显示需要核对的状态，先重新读取详情、个人列表或资料确认结果，再决定是否重试。 |
| 刷新和会话恢复 | 刷新页面后通过接口恢复资料、报名、收藏和最近浏览。后端重启造成会话失效时重新登录，随后仍能读取 MySQL 已保存的数据。 |

## 错误码与错误对象

前端按 HTTP 状态和 `code` 判断处理分支，用 `message` 显示说明。错误响应包含以下四个字段。

| 字段 | 类型 | 可省略 | 可为 null | 长度或范围 | 格式或允许值 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| `code` | 字符串 | 否 | 否 | — | 下表所列的业务错误码。 | 前端结合 HTTP 状态判断处理分支。 |
| `message` | 字符串 | 否 | 否 | — | — | 可向用户展示的错误说明。 |
| `fieldErrors` | 数组 | 否 | 否 | `INVALID_ARGUMENT` 时至少有一项，其他错误为 `[]`。 | 元素是含 `field` 和 `message` 两个字符串字段的对象。 | 用于指出参数或字段错误。 |
| `details` | 对象 | 否 | 是 | `SCHEDULE_CONFLICT` 的 `conflicts` 数组至少有一项。 | `SCHEDULE_CONFLICT` 时为含 `conflicts` 的对象，其他错误为 `null`。 | `conflicts` 的元素是[冲突活动](#冲突活动)。 |

`INVALID_ARGUMENT` 的 `fieldErrors` 按出错参数或字段定位。正文缺失、无法解析为合法 JSON 对象、出现重复字段或操作收到不允许的正文时用 `body`。日期范围顺序错误时用 `to`。同一字段最多出现一项，数组顺序可变。

| HTTP 状态 | 业务错误码 | 触发条件 |
| --- | --- | --- |
| `400` | `INVALID_ARGUMENT` | 请求结构、参数或字段不符合约定。 |
| `401` | `AUTH_REQUIRED` | 需要登录的接口缺少有效的已认证会话。 |
| `401` | `INVALID_CREDENTIALS` | 登录参数格式合法，账号不存在或密码不匹配。 |
| `403` | `CSRF_FAILED` | 写请求缺少有效的 CSRF 令牌。 |
| `403` | `ADMIN_REQUIRED` | 会话已登录，但角色不是 `ADMIN`。 |
| `404` | `ACTIVITY_NOT_FOUND` | 活动 ID 合法，但对应活动不存在。 |
| `409` | `USERNAME_TAKEN` | 规范化后的账号已注册。 |
| `409` | `CAPACITY_BELOW_REGISTRATIONS` | 管理员修改活动名额时，新的有限名额小于当前有效报名人数。 |
| `409` | `REGISTRATION_CLOSED` | 新增报名时已到有效截止时间。 |
| `409` | `REGISTRATION_FULL` | 截止前，新增报名时有限名额已用完。 |
| `409` | `SCHEDULE_CONFLICT` | 报名通过截止和名额检查，但存在时间冲突且未确认继续。 |
| `415` | `UNSUPPORTED_MEDIA_TYPE` | JSON 请求正文非空，媒体类型缺失、不受支持或声明了非 UTF-8 字符集。 |
| `500` | `INTERNAL_ERROR` | 服务端处理失败。 |
