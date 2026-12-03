# Mango Headscale 部署

此配置在 `mango` 上以独立的 `lexaid-mango` Compose 项目运行，网页只绑定 Headscale 地址 `100.64.0.2:18443`。与现有 LexAid 生产库、Mango 上的其他容器及端口隔离。

工作目录：`/opt/lexaid-mango`。需包含 `compose.yaml`、`nginx.conf`、`import-data.sh`、`app/lexaid.jar`、`web/`、`init/` 和服务器专有的 `secrets/`。其中 `import-data.sh` 复用仓库中的 `deploy/production/import-data.sh`。

`secrets/db.env` 包含 `MYSQL_DATABASE`、`MYSQL_USER`、`MYSQL_PASSWORD` 和 `MYSQL_ROOT_PASSWORD`。`secrets/backend.env` 包含 `SPRING_PROFILES_ACTIVE=prod`、`SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME`、`SPRING_DATASOURCE_PASSWORD` 和 `APP_JWT_SECRET`。`secrets/deepseek.env` 可先设置空的 `DEEPSEEK_API_KEY`。这些文件权限应为 `600`，不可提交入库。

邮箱验证和找回密码还需在 `secrets/backend.env` 设置 `APP_MAIL_ENABLED=true`、`APP_PUBLIC_BASE_URL=http://100.64.0.2:18443`、`SMTP_HOST`、`SMTP_PORT`、`SMTP_USERNAME`、`SMTP_PASSWORD`、`SMTP_FROM`。Mango 到当前邮箱服务器的 TLS 握手需要设置 `SMTP_SSL_SOCKET_FACTORY=com.lexaid.auth.NoSniMailSocketFactory`；证书和主机名校验仍然启用。邮箱密码仅保存在服务器配置中。已有数据库先运行 `backend/src/main/resources/email-auth.sql`。

先构建 JAR 和前端，运行 `python3 deploy/production/prepare-seed.py <输出目录>`，把种子文件上传至 `init/`。在服务器运行 `docker compose up -d database`，等待健康后运行 `./import-data.sh`。导入完成后运行 `docker compose up -d backend web`。

访问地址为 `http://100.64.0.2:18443/`（仅 Headscale 节点）。当前 Headscale 控制端不能签发 TLS 证书；若需要浏览器麦克风等要求安全上下文的功能，须另外配置受信任的 HTTPS 入口。
