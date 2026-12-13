SHELL := /bin/sh
ENV_FILE ?= $(if $(wildcard .env),.env,.env.example)
COMPOSE := docker compose --env-file $(ENV_FILE) -f docker-compose.yml
COMPOSE_EXTERNAL := $(COMPOSE) -f docker-compose.external.yml
COMPOSE_XHS_ONLY := docker compose --env-file $(ENV_FILE) -f docker-compose.xhs-worker.yml

.DEFAULT_GOAL := help

.PHONY: help init config external-config xhs-config build up down pull external-up external-down xhs-up xhs-down restart logs ps test test-backend test-frontend

help: ## 显示可用运维与开发命令
	@awk 'BEGIN {FS = ":.*## "; printf "Auto-X-Java 常用命令:\n"} /^[a-zA-Z0-9_-]+:.*## / {printf "  %-16s %s\n", $$1, $$2}' $(MAKEFILE_LIST)

init: ## 从模板生成本地 .env 配置文件（已存在则不覆盖）
	@test -f .env || install -m 600 .env.example .env
	@chmod 600 .env
	@echo "已准备环境变量文件: .env"

config: ## 校验单机全栈 Docker Compose 配置语法
	$(COMPOSE) config --quiet

external-config: ## 校验外部 PostgreSQL / Nacos 覆盖配置语法
	docker compose --env-file .env.external.example -f docker-compose.yml -f docker-compose.external.yml config --quiet

xhs-config: ## 校验独立 xhs-worker 节点配置语法
	docker compose --env-file .env.external.example -f docker-compose.xhs-worker.yml config --quiet

build: ## 本地构建 backend、xhs-worker 与 frontend 三个容器镜像
	$(COMPOSE) build

pull: ## 从镜像仓库拉取最新预构建镜像
	$(COMPOSE) pull backend xhs-worker frontend

up: ## 一键构建并启动全栈服务（PostgreSQL + Nacos 3 + 主后端 + 小红书执行器 + 前端）
	$(COMPOSE) up -d --build

down: ## 停止并移除容器（保留数据库与业务持久卷）
	$(COMPOSE) down

external-up: ## 使用外部 PostgreSQL 与 Nacos 3 启动业务容器
	$(COMPOSE_EXTERNAL) up -d backend xhs-worker frontend

external-down: ## 停止外部基础设施模式下的业务容器
	$(COMPOSE_EXTERNAL) down

xhs-up: ## 在独立浏览器节点仅启动 xhs-worker 服务
	$(COMPOSE_XHS_ONLY) up -d

xhs-down: ## 停止独立浏览器节点上的 xhs-worker 服务
	$(COMPOSE_XHS_ONLY) down

restart: ## 重启主后端、小红书执行器与前端容器
	$(COMPOSE) restart backend xhs-worker frontend

logs: ## 实时查看业务服务日志
	$(COMPOSE) logs -f --tail=200 backend xhs-worker frontend

ps: ## 查看容器运行与健康检查状态
	$(COMPOSE) ps

test: test-backend test-frontend ## 执行前后端全量编译与单元测试

test-backend: ## 执行 Maven 多模块编译与 JUnit 5 单元测试
	cd backend && ./mvnw -B test package

test-frontend: ## 执行前端单元测试、TypeScript 类型检查与生产打包
	cd frontend && npm test && npm run build
