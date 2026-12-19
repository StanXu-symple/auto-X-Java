# Auto-X-Java（X Sentinel Java 17 + Vue 3 全栈版）

基于 **Vue 3 + JDK 17 + Spring Boot 3.5 + Spring Cloud 2025 + Nacos 3 SDK + OpenFeign + PostgreSQL + MyBatis-Plus** 完整实现的 X（Twitter）公开账号监听、AI 深度创作与小红书/QQ 多渠道分发管理平台。

详细的架构规范、模块边界、面向接口编程要求与编码准则请查阅 [AGENTS.md](./AGENTS.md)。

---

## 一、架构与工程目录

除小红书浏览器执行器保留为独立部署运行的微服务（`auto-x-xhs-worker`）外，原项目的认证中心、管理 API、X 轮询、Skill 管理、AI 创作、QQ 投递服务全部**去微服务化**，按业务职责拆分为清晰的 Maven Module，由 `auto-x-server` 统一聚合打包运行，且**首版已彻底去除监控模块**。

```text
auto-X-Java/
├── .github/workflows/
│   ├── ci.yml                    # GitHub Actions 持续集成（JDK 17 + Vue 3 + Compose 校验）
│   └── publish-images.yml        # GitHub Actions 自动构建并推送 GHCR 容器镜像
├── AGENTS.md                     # 项目长期 AI 架构记忆与编码规范文件
├── Makefile                      # Docker 部署与本地测试快捷命令
├── docker-compose.yml            # 单机全栈一键编排（PostgreSQL 17 + Nacos 3 + 主服务 + 小红书执行器 + 前端）
├── docker-compose.external.yml   # 外部 PostgreSQL + 外部 Nacos 3 生产覆盖编排
├── docker-compose.xhs-worker.yml # 小红书执行器独立节点部署编排
├── .env.example                  # 单机全栈环境变量模板
├── .env.external.example         # 外部基础设施/多节点环境变量模板
├── sql/
│   └── schema.sql                # PostgreSQL 核心业务建表脚本（首次启动自动挂载初始化）
├── backend/                      # Maven 多模块后端父工程（JDK 17）
│   ├── Dockerfile                # 多阶段多目标构建（target: backend / target: xhs-worker）
│   ├── pom.xml
│   ├── auto-x-common/            # 公共基础模块：常量、枚举、统一异常、AES-256-GCM 加密、Jackson/MyBatis-Plus 配置
│   ├── auto-x-api/               # OpenFeign 服务间契约：主服务与 xhs-worker 双向 Feign 接口及内部鉴权拦截器
│   ├── auto-x-auth/              # 认证鉴权模块：Argon2id 密码哈希、JWT 会话持久化与吊销、鉴权拦截器
│   ├── auto-x-poller/            # X 监听采集模块：官方 X API v2 / twscrape、动态轮询、原帖截图与仪表盘
│   ├── auto-x-skill/             # 提示词与监听配置模块：自定义提示词、GitHub SKILL.md 导入、AI 监听任务与历史回填
│   ├── auto-x-ai/                # AI 创作模块：AI 数据源、草稿生成、作者画像、文章与发布对账
│   ├── auto-x-qq/                # QQ 渠道模块：腾讯 QQ 机器人、群目标、占位符、模板、定时任务与 Ed25519 Webhook 验签
│   ├── auto-x-server/            # 主后端聚合可运行服务（端口 8200，注册 Nacos：xsentinel-backend）
│   └── auto-x-xhs-worker/        # 小红书独立浏览器执行器微服务（端口 8006，注册 Nacos：xsentinel-xhs-worker）
└── frontend/                     # Vue 3 + TypeScript + Vite + Ant Design Vue 4 管理控制台（内置 Dockerfile + Nginx）
```

---

## 二、Docker 容器化一键部署（推荐）

需要 **Docker 24+** 与 **Docker Compose v2.24+**。

登录管理台后，在 **配置 → 注册中心**（`/registry`）可只读查看主服务当前 `NACOS_NAMESPACE`、`NACOS_GROUP` 下的服务和实例。页面复用服务发现连接，不需要开放 Nacos 控制台端口。健康状态来自 Nacos，不代表主服务到该地址的网络一定可达。

### 1. 单机全栈部署（内置 PostgreSQL 17 + Nacos 3.0.3）

```bash
# 1. 生成环境变量配置文件
install -m 600 .env.example .env

# 2. 编辑 .env，使用 openssl rand -hex 32 替换以下生产安全密钥与密码：
#    POSTGRES_PASSWORD、ADMIN_PASSWORD、JWT_SECRET_KEY、X_TOKEN_ENCRYPTION_KEY、INTERNAL_SERVICE_TOKEN

# 3. 一键构建并后台启动全部容器（PostgreSQL 首次启动会自动执行 sql/schema.sql 建表）
make up
# 或直接执行：
# docker compose --env-file .env up -d --build

# 4. 查看服务健康检查状态
make ps
```

启动完成后访问 `http://localhost:8080`（默认端口由 `APP_PORT` 控制），使用 `.env` 中配置的 `ADMIN_USERNAME` / `ADMIN_PASSWORD` 登录。

### 2. 使用外部 PostgreSQL 与外部 Nacos 3 部署

当已有独立维护的 PostgreSQL 与 Nacos 3 服务时（先在目标 PostgreSQL 执行一次 `psql -U xsentinel -d xsentinel -f sql/schema.sql`）：

```bash
install -m 600 .env.external.example .env.external
# 编辑 .env.external 填写外部 POSTGRES_HOST、NACOS_SERVER_ADDR 及安全密钥

docker compose --env-file .env.external \
  -f docker-compose.yml \
  -f docker-compose.external.yml \
  up -d backend xhs-worker frontend
```

**更新已有部署**：使用 `bash kejilion.sh app auto-x-java` 的菜单 2 更新时，无需重建数据库。主服务启动时按 `application.yml` 中的 `spring.sql.init.schema-locations` 顺序执行[幂等增量脚本](backend/auto-x-server/src/main/resources/db/migrations/)，执行失败时停止启动。后续新增迁移需同时更新此列表和新库的 `sql/schema.sql`。

若应用数据库账号没有改表权限，请先由表所有者按顺序执行对应脚本，再为主服务容器设置 `SPRING_SQL_INIT_MODE=never`。此模式下后续升级也需手动迁移。

### 3. 将 `xhs-worker` 拆分部署至独立浏览器服务器节点

在核心节点仅启动 `backend` 与 `frontend`：

```bash
docker compose --env-file .env.external \
  -f docker-compose.yml \
  -f docker-compose.external.yml \
  up -d backend frontend
```

在专用浏览器节点单独启动 `xhs-worker`（保持相同的 PostgreSQL、Nacos 3、`X_TOKEN_ENCRYPTION_KEY` 与 `INTERNAL_SERVICE_TOKEN`，并设置主节点可达的 `XHS_NACOS_ADVERTISE_IP`）：

```bash
docker compose --env-file .env.external \
  -f docker-compose.xhs-worker.yml \
  up -d
```

### QQ 机器人在线状态

主服务默认每 5 秒同步启用的机器人，通过 WebSocket 接收群事件，HTTP 负责发消息。仅在网关确认鉴权或恢复会话后显示“在线”。凭证测试只检查访问令牌。机器人列表每 10 秒刷新状态，悬停可查看最近的连接错误。若机器人已在群内但列表为空，可在上线后于群内 @ 机器人触发记录。

连接状态保存在单个主服务进程内，目前支持单分片机器人。仅使用 Webhook 时，可在主服务配置 `autox.qq.gateway-enabled=false`，此时网关显示离线，不影响 HTTP 投递和回调。

---

## 三、GitHub Actions CI/CD 自动化流水线

仓库内置两条 GitHub Actions 工作流：

1. **持续集成校验（[`.github/workflows/ci.yml`](./.github/workflows/ci.yml)）**：
   - 在推送或提交 PR 至 `main` / `dev` 分支时自动触发。
   - 并行执行 **JDK 17 Maven 全模块编译打包与 JUnit 5 单测**、**Vue 3 前端 80 项单测与 TypeScript 生产构建**、**三套 Docker Compose 编排语法校验**。
2. **容器镜像发布（[`.github/workflows/publish-images.yml`](./.github/workflows/publish-images.yml)）**：
   - 在推送至 `main` 分支、推送 `v*.*.*` 版本 Tag 或手动触发 `workflow_dispatch` 时运行。
   - 先通过前后端单测门禁，随后通过 Docker Buildx 构建并自动推送三套镜像至 GitHub Container Registry（`ghcr.io`），同时生成 `latest` 与不可变提交标签 `sha-<commit>`：
     - `ghcr.io/<owner>/auto-x-java-backend`
     - `ghcr.io/<owner>/auto-x-java-xhs-worker`
     - `ghcr.io/<owner>/auto-x-java-frontend`

生产服务器可直接拉取 GHCR 预构建镜像更新而无需在服务器本地编译：

```bash
docker compose --env-file .env pull backend xhs-worker frontend
docker compose --env-file .env up -d
```

---

## 四、本地源码开发调试

```bash
# 后端编译与单元测试
cd backend
./mvnw clean test package

# 前端开发与测试
cd ../frontend
npm install
npm test
npm run dev
```

### twscrape 轮询排查

凭据测试查询公开账号 `@X`，仅表示用户查询可用。实际轮询首次解析目标账号的数字 ID，再按是否包含回复选择时间线接口。部署后可手动轮询一个近期发过帖的账号，在 `/polling-logs` 核对拉取数量及 HTTP 状态。

若日志出现 HTTP 404，请先核对对应的网页端查询标识，不要直接判定 Cookie 失效。可在主服务配置中覆盖 `auto-x.twscrape.user-query-id`（`UserByScreenName`）、`auto-x.twscrape.tweets-query-id`（`UserTweets`）或 `auto-x.twscrape.replies-query-id`（`UserTweetsAndReplies`）。值只填标识，不含路径。401/403 表示访问被拒，429 表示限流。
