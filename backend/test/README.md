# 后端 HTTP 集成测试

从仓库根目录运行。需要 JDK 17+、Maven 3.6.3+、MySQL 8.0.16+ 的服务端和命令行客户端、Python 3.9+ 和 requests 2.x。测试只使用本机回环地址，不要求启动已有的 MySQL 服务或提供任何现有账号密码。

```powershell
python -m pip install -r backend/test/requirements.txt
mvn -f backend/pom.xml package
python -B backend/test/run.py
```

如果没有全局 Maven，可用 IDEA 的 Maven 面板执行 backend 的 `package`，或把第二条命令中的 `mvn` 换成 `& "本机 Maven 目录\bin\mvn.cmd"`。代码改动后需重新打包。脚本读取 `backend/target` 里的应用 JAR，独立于 Maven 的 `test` 阶段运行。

脚本默认在 Windows 的 `C:\Program Files\MySQL\MySQL Server 8.0\bin` 和 PATH 寻找 `mysqld`、`mysql`。安装在其他位置时，先设置 `$env:MYSQL_BIN` 指向二者所在目录。运行账户需能创建临时目录和启动本地子进程。

## 隔离和检查方式

- `run.py` 在临时目录初始化全新的 MySQL 数据目录。初始化阶段可能提示 root 初始密码为空，首次启动时通过 init-file 设置随机密码并创建专用库。每个用例清空临时库中的五张表，再导入 `database/init.sql`。退出时关闭应用、MySQL 并清理临时目录。
- `support.py` 通过 HTTP 会话处理 Cookie、CSRF、响应格式和错误码。运行结束后按请求方法和路径与 `docs/api.md` 的接口标题比对，每个接口都需要至少一次 2xx 响应。用例失败或接口遗漏时进程返回非零退出码。
- `test_api.py` 覆盖账号、权限、活动发现、筛选排序、收藏、最近浏览、会话和重启持久化。
- `test_registration.py` 覆盖报名、取消、截止与名额、冲突确认、日程筛选和按上海日期分组的提醒。
- `test_admin.py` 覆盖活动维护、发布和下架、保留及取消下架活动的报名、名单与统计。
- `test_concurrency.py` 用线程屏障和独立 HTTP 会话同时发起请求，验证账号去重、收藏和浏览幂等、多人抢最后一个名额、同一用户的并发报名与取消、时间冲突、改名额、下架和统计快照。

范围限于功能清单里可从后端验证的行为。并发用例检查业务约束，不测吞吐量。页面跳转、日历渲染及提示样式需要前端单独验收。
