# 云烨 API 部署（博客机）

- 目录：`/www/wwwroot/yunye-api`（server.js + node_modules + data/yunye.db）
- 进程：`pm2 start server.js --name yunye-api`；开机自启 `pm2 save`
- 监听：`127.0.0.1:3210`，由 nginx `location ^~ /yunye/api/` 反代到 `https://lizyi.asia/yunye/api/`；WebSocket 走 `/yunye/ws`
- 数据库：SQLite（better-sqlite3），`data/yunye.db`，首次启动自动建表并写入演示账号
- 演示账号：yunye / zhang / mama / chenchen，密码均为 123456
- 更新：把新 server.js 覆盖到该目录后 `pm2 restart yunye-api`