# ============================================================================
# Auto-X-Java 后端多阶段多目标 Dockerfile
# Target 1: backend    -> 主后端聚合服务（auto-x-server，轻量无浏览器 JRE 17 镜像）
# Target 2: xhs-worker -> 小红书独立浏览器执行器服务（auto-x-xhs-worker，含 Playwright 1.58 运行时）
# ============================================================================

# -------------------- 阶段 1：Maven 多模块统一编译打包 --------------------
FROM maven:3.9.9-eclipse-temurin-17 AS builder

# 默认优先走 Google Cloud Maven Central 镜像（规避云端 CI 访问 repo.maven.apache.org 触发 429 限流），
# 国内服务器本地构建可通过 --build-arg MAVEN_MIRROR_URL=https://maven.aliyun.com/repository/public/ 切换加速源
ARG MAVEN_MIRROR_URL=https://maven-central.storage-download.googleapis.com/maven2/

ENV MAVEN_OPTS="-Daether.connector.http.retryHandler.count=6 -Daether.connector.http.retryHandler.interval=10000 -Daether.transport.http.retryHandler.count=6 -Daether.transport.http.retryHandler.interval=10000 -Daether.connector.basic.threads=3 -Dhttp.keepAlive=true"

WORKDIR /build

RUN mkdir -p /root/.m2 \
    && printf '%s\n' \
      '<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"' \
      '          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"' \
      '          xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.0.0 https://maven.apache.org/xsd/settings-1.0.0.xsd">' \
      '  <profiles>' \
      '    <profile>' \
      '      <id>maven-mirror-primary</id>' \
      '      <repositories>' \
      '        <repository>' \
      '          <id>central-cloud-mirror</id>' \
      "          <url>${MAVEN_MIRROR_URL}</url>" \
      '          <releases><enabled>true</enabled></releases>' \
      '          <snapshots><enabled>false</enabled></snapshots>' \
      '        </repository>' \
      '      </repositories>' \
      '      <pluginRepositories>' \
      '        <pluginRepository>' \
      '          <id>central-cloud-plugin-mirror</id>' \
      "          <url>${MAVEN_MIRROR_URL}</url>" \
      '          <releases><enabled>true</enabled></releases>' \
      '          <snapshots><enabled>false</enabled></snapshots>' \
      '        </pluginRepository>' \
      '      </pluginRepositories>' \
      '    </profile>' \
      '  </profiles>' \
      '  <activeProfiles>' \
      '    <activeProfile>maven-mirror-primary</activeProfile>' \
      '  </activeProfiles>' \
      '</settings>' > /root/.m2/settings.xml

# 先分层复制全部 POM 文件，充分利用 Docker 层缓存加速日常代码提交构建
COPY .mvn ./.mvn
COPY pom.xml ./pom.xml
COPY auto-x-common/pom.xml ./auto-x-common/pom.xml
COPY auto-x-api/pom.xml ./auto-x-api/pom.xml
COPY auto-x-auth/pom.xml ./auto-x-auth/pom.xml
COPY auto-x-poller/pom.xml ./auto-x-poller/pom.xml
COPY auto-x-qq/pom.xml ./auto-x-qq/pom.xml
COPY auto-x-skill/pom.xml ./auto-x-skill/pom.xml
COPY auto-x-ai/pom.xml ./auto-x-ai/pom.xml
COPY auto-x-server/pom.xml ./auto-x-server/pom.xml
COPY auto-x-xhs-worker/pom.xml ./auto-x-xhs-worker/pom.xml

RUN mvn -B -ntp -q dependency:go-offline || true

# 复制全部模块源码并打包两个可执行 Spring Boot Fat JAR
COPY auto-x-common/src ./auto-x-common/src
COPY auto-x-api/src ./auto-x-api/src
COPY auto-x-auth/src ./auto-x-auth/src
COPY auto-x-poller/src ./auto-x-poller/src
COPY auto-x-qq/src ./auto-x-qq/src
COPY auto-x-skill/src ./auto-x-skill/src
COPY auto-x-ai/src ./auto-x-ai/src
COPY auto-x-server/src ./auto-x-server/src
COPY auto-x-xhs-worker/src ./auto-x-xhs-worker/src

RUN mvn -B -ntp clean package -DskipTests


# -------------------- 目标镜像 1：主后端聚合服务（无浏览器依赖） --------------------
FROM eclipse-temurin:17-jre-jammy AS backend

ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    STORAGE_ROOT_DIR=/var/lib/xsentinel/storage \
    JAVA_OPTS="-Xms256m -Xmx768m -XX:+UseG1GC -Dfile.encoding=UTF-8"

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl ca-certificates tzdata \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --home-dir /app app \
    && mkdir -p /var/lib/xsentinel/storage /var/log/xsentinel \
    && chown -R app:app /app /var/lib/xsentinel /var/log/xsentinel

COPY --from=builder --chown=app:app /build/auto-x-server/target/auto-x-server-*.jar /app/app.jar

USER app

EXPOSE 8200

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
  CMD curl -fsS http://127.0.0.1:8200/api/v1/health/live || exit 1

ENTRYPOINT ["sh", "-c", "exec java ${JAVA_OPTS} -jar /app/app.jar"]


# -------------------- 目标镜像 2：小红书与原帖截图独立浏览器执行器 --------------------
FROM mcr.microsoft.com/playwright/java:v1.58.0-noble AS xhs-worker

ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 \
    XHS_PROFILE_ROOT_DIR=/var/lib/xsentinel/xhs-profiles \
    XHS_ARTIFACT_TEMP_DIR=/var/lib/xsentinel/xhs-artifacts \
    STORAGE_ROOT_DIR=/var/lib/xsentinel/storage \
    XHS_JAVA_OPTS="-Xms256m -Xmx768m -XX:+UseG1GC -Dfile.encoding=UTF-8"

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl ca-certificates tzdata \
    && rm -rf /var/lib/apt/lists/* \
    && (groupadd --system --gid 10001 app || true) \
    && (useradd --system --uid 10001 --gid 10001 --home-dir /app app || true) \
    && mkdir -p /var/lib/xsentinel/xhs-profiles /var/lib/xsentinel/xhs-artifacts \
                /var/lib/xsentinel/storage /var/log/xsentinel \
    && chown -R 10001:10001 /app /var/lib/xsentinel /var/log/xsentinel \
    && chmod -R a+rX /ms-playwright || true

COPY --from=builder --chown=10001:10001 /build/auto-x-xhs-worker/target/auto-x-xhs-worker-*.jar /app/xhs-worker.jar

USER 10001:10001

EXPOSE 8006

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
  CMD curl -fsS http://127.0.0.1:8006/health/live || exit 1

ENTRYPOINT ["sh", "-c", "exec java ${XHS_JAVA_OPTS} -jar /app/xhs-worker.jar"]
