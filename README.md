# 校园活动发现与个人计划平台

学生登录后可浏览和搜索校园活动、查看活动详情、收藏活动及维护个人资料。活动、用户资料、报名关系、收藏和浏览记录保存在 MySQL。

## 后端启动

后端使用 Spring Boot 4.1.3、内嵌 Tomcat 11 和 Spring JDBC。需要 JDK 17 或以上版本、Maven 3.6.3 或以上版本、MySQL 8.0.16 或以上版本。确认 `mvn -v` 显示 Maven 正在使用所需的 JDK。

1. 在仓库根目录执行以下命令创建本地数据库并导入五张表、三个联调账号和八条活动。将 `root` 换成有建库权限的 MySQL 账号。

   ```powershell
   mysql --user=root -p --execute="CREATE DATABASE IF NOT EXISTS campus_activity_planner CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
   mysql --user=root -p --default-character-set=utf8mb4 campus_activity_planner --execute="source database/init.sql"
   ```

2. 复制 `config/application.properties.example` 为 `config/application.properties`，填写本地 MySQL 用户名和密码。`config/application.properties` 已被 Git 忽略，不会提交到仓库。Spring Boot 会自动读取该文件。

   ```powershell
   Copy-Item config/application.properties.example config/application.properties
   ```

   然后直接启动后端。默认连接 `127.0.0.1:3306/campus_activity_planner`。

   ```powershell
   mvn -f backend/pom.xml spring-boot:run
   ```

3. 后端默认监听 `http://localhost:8080`。前端开发服务器将 `/api` 转发到此地址。先调用 `GET /api/auth/csrf` 获取令牌，再携带会话 Cookie 和 `X-CSRF-TOKEN` 登录。登录成功后，用新会话重新获取令牌。 [API 调用说明](docs/api.md) · [默认测试账号](docs/database.md#默认测试用户)

## 已接入的后端功能

- 账号与个人资料支持注册、登录、退出、读取和保存资料。账号响应包含 `STUDENT` 或 `ADMIN` 角色，管理端接口只接受管理员会话。
- 活动发现支持列表和详情、名称搜索、学院及类别筛选、活动时段筛选、时间及热门排序。每场活动返回当前报名人数、剩余名额和个人报名状态。列表也支持按可报名状态及已有活动时段筛选。
- 最近浏览和收藏按学生保存。详情请求成功后，前端另行调用浏览记录接口。
- 管理端支持查看全部活动、按条件筛选活动、新建活动、编辑活动，以及将活动设为草稿、发布或下架。新建和编辑会校验活动字段、时间、截止时间和报名名额，编辑名额时会检查当前有效报名人数。

活动由 [初始化脚本](database/init.sql) 导入，活动卡片的图片地址由活动数据提供。报名、取消、个人活动计划、日历和近期提示已经接入。

## 前端启动

前端使用 Vue 3、Vue Router、Element Plus 和 Vite，需要 Node.js 18 或以上版本（含 npm）。启动前请先完成上方的数据库初始化并启动后端（监听 `http://localhost:8080`）。

1. 在仓库根目录进入 `frontend` 目录，安装依赖并启动开发服务器：

   ```powershell
   cd frontend
   npm install
   npm run dev
   ```

   > 若在 Windows PowerShell 中遇到执行策略限制无法运行 `npm`，可改用 `npm.cmd install` 和 `npm.cmd run dev`。

2. 前端默认监听 `http://localhost:5173`，并将 `/api` 请求自动转发至 `http://localhost:8080`。在浏览器打开 `http://localhost:5173` 即可使用（测试账号见 [默认测试账号](docs/database.md#默认测试用户)）。

3. 如需构建生产静态资源，可执行：

   ```powershell
   npm run build
   ```

   构建产物输出至 `frontend/dist`。
