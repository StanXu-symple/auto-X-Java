# Auto-X-Java 项目架构与开发规范记忆文件（AGENTS.md）

本文件作为项目的长期 AI 工程记忆与架构准则，后续所有需求迭代、代码重构、缺陷修复及代码审查均必须严格遵循本规范。

---

## 一、项目定位与总体架构原则

1. **项目目标**：基于 **Vue 3 + Java 17** 完整实现 `auto-X`（X Sentinel）平台的核心业务功能，涵盖管理员认证鉴权、X（Twitter）多数据源监听与动态轮询、原帖截图采集、AI 数据源管理、Skills 与提示词管理（含 GitHub 仓库导入与 AI 自动生成提示词）、AI 监听任务与历史回填、AI 草稿创作与作者画像演进、智能体多轮流式对话（SSE）、Agent 节点与流程编排、文章管理与多渠道分发对账、腾讯 QQ 开放平台机器人推送与定时任务、小红书登录态与图文发布管理。
2. **去微服务化与独立执行器边界**：
   - **主后端聚合服务（`auto-x-server`）**：除小红书浏览器执行器外，原项目的其余微服务（原认证中心 `auth-center`、管理后台 `backend`、X 轮询 `worker`、Skill 管理 `skill-worker`、AI 创作与编排 `ai-worker`、QQ 投递 `qq-worker`）全部**去微服务化**，按业务职责拆分为独立的 **Maven Module**，由 `auto-x-server` 统一聚合打包为单一 Spring Boot 服务进程部署运行。
   - **小红书独立执行器服务（`auto-x-xhs-worker`）**：保留为**单独部署运行的 Spring Boot 微服务**，独占浏览器运行时（Playwright 持久化上下文池）及小红书登录态校验、图文自动发布、安全验证二维码实时采集、X 公开原帖 DOM 校验截图能力。
   - **首版去监控化**：首版**彻底去除监控模块**（不包含原 `monitor-center`、`monitor-agent`、主机/容器资源采样、Prometheus/Grafana 监控面板及前端运行监控/日志监控页面）。
3. **注册发现与服务间通信**：
   - 注册中心与配置中心统一使用 **Nacos 3 版本 Java SDK**（`com.alibaba.nacos:nacos-client` 3.x + Spring Cloud Alibaba 2025 Nacos Discovery/Config）。
   - `auto-x-server` 与 `auto-x-xhs-worker` 之间的双向服务调用（任务提交、任务查询、验证二维码拉取、原帖截图下载、发布完成异步回调 `/api/v1/internal/xhs/jobs/{jobId}/completion`）统一使用 **Spring Cloud OpenFeign** 管理，通过 `auto-x-api` 模块共享强类型接口契约与内部鉴权拦截器。

---

## 二、主技术栈规范

| 领域 | 技术选型 | 强制约束说明 |
| :--- | :--- | :--- |
| **JDK 版本** | **JDK 17** | 启用 Java 17 语言特性，禁止降级兼容 JDK 8 |
| **核心框架** | **Spring Boot 3.5.x** | 基于 Jakarta EE（`jakarta.*` 命名空间） |
| **微服务中间件** | **Spring Cloud 2025.0.x + Spring Cloud Alibaba 2025.0.x** | 集成 **Nacos 3 SDK** 注册发现与 **OpenFeign** + Spring Cloud LoadBalancer |
| **构建工具** | **Apache Maven** | 父子多模块依赖管理，版本号统一收敛至根 `pom.xml` 的 `<dependencyManagement>` |
| **数据库** | **PostgreSQL** | 生产与开发测试均使用 PostgreSQL，**严禁使用 H2、HSQLDB、SQLite 等任何内存数据库** |
| **持久层框架** | **MyBatis-Plus 3.5.x** | 结合 `mybatis-plus-spring-boot3-starter` 与 `mybatis-plus-jsqlparser`，复杂查询统一编写 Mapper XML |
| **浏览器自动化** | **Playwright for Java** | 仅在独立服务 `auto-x-xhs-worker` 内依赖，与主服务解耦 |
| **前端技术栈** | **Vue 3 + TypeScript + Vite + Pinia + Ant Design Vue 4** | 便当盒网格（Bento Box Grid）视觉风格（规范见 `design-system/auto-x-bento/MASTER.md`），无监控页面，接口契约与 `/api/v1` 对齐 |

---

## 三、Maven 多模块划分规范

后端工程位于 `backend/` 目录，父工程 `auto-x-parent` 统一管理以下模块：

```text
backend/
├── pom.xml                       # 父 POM：统一管理 JDK 17、Spring Boot 3、Spring Cloud、Nacos 3、MyBatis-Plus 版本
├── auto-x-common/                # 公共基础模块：常量类、公共枚举、统一异常、分页模型、加解密组件、基础过滤器与拦截器接口
├── auto-x-api/                   # 服务契约模块：OpenFeign 客户端接口、跨服务请求/响应 DTO、Feign 内部令牌拦截器
├── auto-x-auth/                  # 认证鉴权模块（原 auth-center）：管理员登录/登出/改密、JWT 会话持久化与吊销、鉴权拦截器
├── auto-x-poller/                # 监听采集模块（原 worker）：X 数据源凭据、监听账号管理、动态轮询调度、推文入库、轮询日志、仪表盘概览
├── auto-x-skill/                 # 技能与监听配置模块（原 skill-worker）：提示词/Skills 管理、GitHub 导入、AI 监听任务与历史回填管理
├── auto-x-ai/                    # AI 创作与智能体模块（原 ai-worker）：AI 数据源、草稿生成、作者画像、文章管理与发布对账、智能体流式对话、Agent 节点与流程编排
├── auto-x-qq/                    # QQ 渠道模块（原 qq-worker）：QQ 机器人、群目标、占位符、消息模板、定时推送任务、投递执行器与 Webhook 回调
├── auto-x-server/                # 主后端可运行服务：聚合业务模块、统一 Web/MyBatis-Plus/Nacos/Feign 配置、数据库启动种子初始化
└── auto-x-xhs-worker/            # 小红书独立执行器服务：单独部署运行，负责小红书登录/图文发布/验证二维码/原帖截图执行及 OpenFeign 完成回调
```

---

## 四、包结构（Package）与面向接口编程规范

### 1. 标准包分层要求
各模块必须严格按职责划分清晰的 package，禁止跨层混乱放置类文件：

- `controller`：HTTP / SSE / Webhook 接口控制器层，仅负责参数校验、调用 `service` 接口、组装响应，不编写业务细节与 SQL 拼装。
- `service`：业务服务**接口层**（`XxxService`），面向接口编程，定义清晰的业务方法契约。
- `service.impl`：业务服务**实现层**（`XxxServiceImpl`），承载事务边界（`@Transactional`）与核心业务逻辑。
- `mapper`：MyBatis-Plus 数据访问接口层（`XxxMapper extends BaseMapper<XxxEntity>`），仅与数据库交互。
- `components`：可复用的独立业务组件、外部第三方协议客户端接口及实现（如 X 官方/twscrape 客户端、OpenAI Responses 客户端、腾讯 QQ 开放平台客户端、GitHub Skill 拉取器、后台定时任务执行器、Playwright 浏览器池等）。外部适配器同样遵循“接口 + 实现类”设计。
- `config`：Spring `@Configuration` 配置类与 `@ConfigurationProperties` 属性绑定类（如 MyBatis-Plus 配置、线程池配置、WebMvc 配置、Jackson 配置、OpenFeign 配置、CORS 配置）。
- `filter`：Servlet `Filter` 过滤器层（如请求链路 TraceId 注入过滤器、请求耗时与安全头过滤器）。
- `interceptor`：Spring MVC `HandlerInterceptor` 与 Feign `RequestInterceptor` 拦截器层（如管理员 Bearer 会话鉴权拦截器、内部微服务令牌校验拦截器）。
- 领域支撑包：`entity`（数据库实体）、`dto`（入参传输对象）、`vo`（出参视图对象）、`enums`（业务与状态枚举）、`constant`（架构与业务常量）、`exception`（异常与全局异常处理）、`feign`（OpenFeign 接口声明）。

### 2. SQL XML 资源目录规范
- 所有 MyBatis XML 映射文件**统一放置在 `src/main/resources/mapper/` 目录下，并按业务域划分子目录**：
  - `resources/mapper/auth/*Mapper.xml`（管理员与认证会话相关 SQL）
  - `resources/mapper/monitor/*Mapper.xml`（监听账号、推文、轮询日志、原帖截图相关 SQL）
  - `resources/mapper/system/*Mapper.xml`（全局系统设置相关 SQL）
  - `resources/mapper/skill/*Mapper.xml`（Skills、功能点、AI 监听任务、回填与事件相关 SQL）
  - `resources/mapper/ai/*Mapper.xml`（AI 数据源、创作设置、生成任务、智能体对话、Agent 节点与工作流相关 SQL）
  - `resources/mapper/article/*Mapper.xml`（文章草稿、发布尝试记录、自动发布分发相关 SQL）
  - `resources/mapper/qq/*Mapper.xml`（QQ 机器人、已入群记录、通知目标、占位符、模板、定时任务、投递队列相关 SQL）
  - `resources/mapper/xhs/*Mapper.xml`（小红书凭据、浏览器持久化任务结果相关 SQL）
- MyBatis-Plus 统一配置 `mapper-locations: classpath*:mapper/**/*.xml`。

### 3. Bean 注入合理化规范
- **强制构造器注入**：所有 `@Controller`、`@RestController`、`@Service`、`@Component` 均采用构造器注入（显式构造函数或 `@RequiredArgsConstructor`），**严禁字段级 `@Autowired` 注入**。
- **依赖单向无环**：`controller -> service -> components / mapper`，跨模块复用通过高层业务接口或事件/契约衔接，禁止出现循环依赖及 `@Lazy` 掩盖设计缺陷。
- **配置属性类型安全**：配置项优先通过 `@ConfigurationProperties` 映射为结构化配置 Bean，避免到处散落魔法字符串 `@Value`。

---

## 五、代码编写规范、常量/枚举管理与全中文注释要求

1. **零硬编码字符串与零魔法值**：
   - 所有 HTTP 请求头、Nacos 服务名与分组、系统配置键（`app_settings.key`）、缓存/锁前缀、时间格式、正则表达式、默认分页参数、平台限制阈值等，必须按架构与业务域分类沉淀至 `constant` 包下的常量类（`private constructor` + `public static final`）。
   - 所有状态流转值、数据源类型、推文类型、触发来源、任务状态、节点类型、发布渠道、核对决策、定时频率、错误码等，必须使用 `enums` 包下的强类型枚举类统一管理，并提供清晰的 `code`、`description` 与 `fromCode` 转换方法，**严禁在业务判断中直接出现 `"queued"`、`"succeeded"`、`"xhs"` 等裸字符串硬编码**。
2. **拒绝晦涩代码块**：
   - 保持代码扁平直观，使用卫语句（Guard Clauses）提前返回，避免超过 3 层的深层嵌套。
   - 禁止编写超长链式嵌套 Stream/Lambda 或难以调试的隐式副作用表达式；复杂数据转换拆分为语义明确的命名私有方法。
3. **全中文注释规范**：
   - **项目中所有类注释、接口方法注释、枚举说明、字段说明以及行内逻辑注释必须 100% 使用规范中文**。
   - 核心且复杂的业务逻辑（如：轮询分页高水位 `last_tweet_id` 推进与 `poll_generation` 并发栅栏、PostgreSQL `FOR UPDATE SKIP LOCKED` 任务原子抢占与租约续期、AES-256-GCM 凭据加解密、AI 监听任务快照冻结与队列去留决策、小红书异步发布结果持久化与不确定态防重对账、智能体 SSE 增量流转发、QQ 定时任务下次执行时间推算等）**必须编写详尽的中文步骤注释与设计意图说明**。
4. **前后端接口协议一致性**：
   - 对外管理 API 统一挂载于 `/api/v1` 前缀（腾讯 QQ 平台回调固定为 `/qq/webhook`，内部 Feign 接口挂载于 `/api/v1/internal` 或 `xhs-worker` 的 `/v1`）。
   - JSON 序列化统一采用 `snake_case` 字段命名，时间统一输出 UTC ISO-8601 字符串（`yyyy-MM-dd'T'HH:mm:ss'Z'`）。
   - 统一异常响应同时包含 `detail`、`message` 及结构化 `error: { code, message, details }`，确保与 Vue 3 前端错误处理与状态码拦截 100% 兼容。

---

## 六、Docker 容器化部署与 GitHub Actions 流水线规范

1. **多阶段多目标容器镜像划分**：
   - `backend/Dockerfile` 采用多阶段构建：编译阶段统一使用 `maven:3.9.9-eclipse-temurin-17` 打包全模块，运行阶段拆分为两个解耦 Target：
     - `target: backend`（对应 `auto-x-server`）：基于轻量 `eclipse-temurin:17-jre-jammy`，**不包含任何浏览器二进制依赖**，以非 root 用户（`10001:10001`）运行，暴露 `8200` 端口。
     - `target: xhs-worker`（对应 `auto-x-xhs-worker`）：基于官方 `mcr.microsoft.com/playwright/java:v1.58.0-noble`（与 `pom.xml` 中 Playwright 版本严格一致），内置无头浏览器及系统依赖，暴露 `8006` 端口并配置 `1gb` `/dev/shm` 共享内存。
   - `frontend/Dockerfile`：使用 `node:22-alpine` 构建生产静态包，由 `nginx:1.27-alpine` 托管 SPA 并反向代理 `/api/` 与 `/qq/webhook` 到 `backend:8200`（支持 SSE 流式无缓冲转发与 `100m` 图片上传请求体）。
2. **Docker Compose 拓扑模式**：
   - `docker-compose.yml`：单机全栈一键编排（`postgres:17-alpine` 自动挂载 `sql/schema.sql` 初始化库表 + `nacos/nacos-server:v3.0.3` Standalone 模式 + `backend` + `xhs-worker` + `frontend`）。
   - `docker-compose.external.yml`：连接外部托管 PostgreSQL 与外部 Nacos 3 集群的生产覆盖配置。
   - `docker-compose.xhs-worker.yml`：将 `xhs-worker` 单独部署在专用浏览器服务器节点的独立编排文件（需配置可达的 `XHS_NACOS_ADVERTISE_IP` 及与主服务一致的 `X_TOKEN_ENCRYPTION_KEY`、`INTERNAL_SERVICE_TOKEN`）。
3. **GitHub Actions CI/CD 规范**：
   - `.github/workflows/ci.yml`：在 `push` / `pull_request`（`main`、`dev`）时并行执行 JDK 17 Maven 全模块编译与 JUnit 5 单测、Node 22 前端单测与 `vue-tsc` 构建校验，以及三套 Docker Compose 配置语法检查。
   - `.github/workflows/publish-images.yml`：在质量门禁通过后，使用 Docker Buildx 与 GitHub Actions 缓存自动构建并推送 `auto-x-java-backend`、`auto-x-java-xhs-worker`、`auto-x-java-frontend` 三套镜像（同时打 `latest`、`sha-<commit>` 及语义化版本标签）至 GitHub Container Registry（`ghcr.io`）。

