-- ============================================================================
-- Auto-X-Java PostgreSQL 核心数据库结构初始化脚本
-- 说明：本项目严格使用 PostgreSQL 数据库，不使用任何内存数据库，首版不包含监控模块表。
-- 所有时间字段统一使用 TIMESTAMPTZ（UTC 存储），JSON 结构字段统一使用 JSONB。
-- ============================================================================

-- 1. 管理员账户表
CREATE TABLE IF NOT EXISTS admins (
    id SERIAL PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    last_login_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_admins_username ON admins (username);

-- 2. 管理员认证会话表
CREATE TABLE IF NOT EXISTS service_auth_sessions (
    sid VARCHAR(36) PRIMARY KEY,
    admin_id INTEGER NOT NULL REFERENCES admins (id) ON DELETE CASCADE,
    jti VARCHAR(36) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ NULL,
    revoke_reason VARCHAR(64) NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at TIMESTAMPTZ NULL
);
CREATE INDEX IF NOT EXISTS ix_service_auth_sessions_admin_id ON service_auth_sessions (admin_id);
CREATE INDEX IF NOT EXISTS ix_service_auth_sessions_expires_at ON service_auth_sessions (expires_at);

-- 3. 令牌吊销记录表
CREATE TABLE IF NOT EXISTS service_auth_revocations (
    jti VARCHAR(36) PRIMARY KEY,
    sid VARCHAR(36) NULL REFERENCES service_auth_sessions (sid) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reason VARCHAR(64) NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_service_auth_revocations_sid ON service_auth_revocations (sid);
CREATE INDEX IF NOT EXISTS ix_service_auth_revocations_expires_at ON service_auth_revocations (expires_at);

-- 4. 认证安全审计日志表
CREATE TABLE IF NOT EXISTS service_auth_audit (
    id BIGSERIAL PRIMARY KEY,
    event_type VARCHAR(64) NOT NULL,
    actor_type VARCHAR(24) NOT NULL,
    actor_id VARCHAR(128) NULL,
    subject VARCHAR(128) NULL,
    audience VARCHAR(128) NULL,
    sid VARCHAR(36) NULL,
    jti VARCHAR(36) NULL,
    success BOOLEAN NOT NULL DEFAULT TRUE,
    remote_address VARCHAR(64) NULL,
    details JSONB NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_service_auth_audit_event_type ON service_auth_audit (event_type);
CREATE INDEX IF NOT EXISTS ix_service_auth_audit_created_at ON service_auth_audit (created_at);

-- 5. 全局配置键值表
CREATE TABLE IF NOT EXISTS app_settings (
    key VARCHAR(64) PRIMARY KEY,
    value JSONB NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 6. X 数据源凭据表（id=1 官方 API Bearer Token，id=2 twscrape Cookie）
CREATE TABLE IF NOT EXISTS x_credentials (
    id INTEGER PRIMARY KEY,
    credential_type VARCHAR(32) NOT NULL UNIQUE,
    encrypted_value TEXT NOT NULL,
    token_hint VARCHAR(32) NOT NULL,
    token_fingerprint VARCHAR(64) NOT NULL,
    acquisition_method VARCHAR(32) NOT NULL,
    verification_status VARCHAR(24) NOT NULL DEFAULT 'unverified',
    version INTEGER NOT NULL DEFAULT 1,
    last_verified_at TIMESTAMPTZ NULL,
    last_error TEXT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_x_credentials_fingerprint ON x_credentials (token_fingerprint);

-- 7. 小红书管理员登录凭据表
CREATE TABLE IF NOT EXISTS xiaohongshu_credentials (
    admin_id INTEGER PRIMARY KEY REFERENCES admins (id) ON DELETE CASCADE,
    encrypted_a1 TEXT NOT NULL,
    encrypted_web_session TEXT NOT NULL,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 8. X 监听账号表
CREATE TABLE IF NOT EXISTS monitored_users (
    id SERIAL PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    x_user_id VARCHAR(32) NULL UNIQUE,
    display_name VARCHAR(128) NULL,
    avatar_url VARCHAR(512) NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    include_replies BOOLEAN NOT NULL DEFAULT TRUE,
    include_retweets BOOLEAN NOT NULL DEFAULT TRUE,
    initial_sync_days INTEGER NULL DEFAULT 7,
    poll_interval_seconds INTEGER NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'idle',
    last_tweet_id VARCHAR(32) NULL,
    pagination_token VARCHAR(512) NULL,
    pagination_since_id VARCHAR(32) NULL,
    pagination_newest_id VARCHAR(32) NULL,
    manual_poll_token VARCHAR(36) NULL,
    poll_generation BIGINT NOT NULL DEFAULT 0,
    last_polled_at TIMESTAMPTZ NULL,
    next_poll_at TIMESTAMPTZ NULL,
    last_error TEXT NULL,
    consecutive_failures INTEGER NOT NULL DEFAULT 0,
    archived_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_monitored_users_due ON monitored_users (is_active, next_poll_at);

-- 9. 采集推文表
CREATE TABLE IF NOT EXISTS tweets (
    id BIGSERIAL PRIMARY KEY,
    tweet_id VARCHAR(32) NOT NULL UNIQUE,
    monitored_user_id INTEGER NOT NULL REFERENCES monitored_users (id) ON DELETE CASCADE,
    author_id VARCHAR(32) NOT NULL,
    text TEXT NOT NULL,
    tweet_type VARCHAR(16) NOT NULL DEFAULT 'original',
    lang VARCHAR(16) NULL,
    conversation_id VARCHAR(32) NULL,
    posted_at TIMESTAMPTZ NOT NULL,
    like_count INTEGER NOT NULL DEFAULT 0,
    retweet_count INTEGER NOT NULL DEFAULT 0,
    reply_count INTEGER NOT NULL DEFAULT 0,
    quote_count INTEGER NOT NULL DEFAULT 0,
    bookmark_count INTEGER NOT NULL DEFAULT 0,
    impression_count BIGINT NOT NULL DEFAULT 0,
    entities JSONB NULL,
    attachments JSONB NULL,
    referenced_tweets JSONB NULL,
    raw_payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    fetched_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tweets_user_posted ON tweets (monitored_user_id, posted_at DESC);
CREATE INDEX IF NOT EXISTS ix_tweets_posted_at ON tweets (posted_at DESC);
CREATE INDEX IF NOT EXISTS ix_tweets_tweet_type ON tweets (tweet_type);

-- 10. 轮询执行记录日志表
CREATE TABLE IF NOT EXISTS polling_logs (
    id BIGSERIAL PRIMARY KEY,
    monitored_user_id INTEGER NOT NULL REFERENCES monitored_users (id) ON DELETE CASCADE,
    trigger VARCHAR(16) NOT NULL DEFAULT 'scheduled',
    status VARCHAR(24) NOT NULL DEFAULT 'running',
    worker_id VARCHAR(128) NULL,
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    finished_at TIMESTAMPTZ NULL,
    duration_ms INTEGER NULL,
    tweets_fetched INTEGER NOT NULL DEFAULT 0,
    tweets_inserted INTEGER NOT NULL DEFAULT 0,
    http_status INTEGER NULL,
    error_message TEXT NULL,
    rate_limit_reset_at TIMESTAMPTZ NULL
);
CREATE INDEX IF NOT EXISTS ix_polling_logs_user_id ON polling_logs (monitored_user_id);
CREATE INDEX IF NOT EXISTS ix_polling_logs_started_status ON polling_logs (started_at DESC, status);

-- 11. 推文原帖截图记录表
CREATE TABLE IF NOT EXISTS tweet_screenshots (
    tweet_id VARCHAR(32) PRIMARY KEY REFERENCES tweets (tweet_id) ON DELETE CASCADE,
    status VARCHAR(16) NOT NULL DEFAULT 'pending',
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    lease_token VARCHAR(36) NULL,
    lease_until TIMESTAMPTZ NULL,
    last_error TEXT NULL,
    image_path VARCHAR(256) NULL,
    sha256 VARCHAR(64) NULL,
    width INTEGER NULL,
    height INTEGER NULL,
    canonical_url VARCHAR(256) NULL,
    author_username VARCHAR(64) NULL,
    captured_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tweet_screenshots_due ON tweet_screenshots (status, next_attempt_at);

-- 12. 统一 AI 数据源配置表（单例 id=1）
CREATE TABLE IF NOT EXISTS ai_data_sources (
    id INTEGER PRIMARY KEY DEFAULT 1,
    name VARCHAR(100) NOT NULL DEFAULT 'OpenAI',
    protocol VARCHAR(32) NOT NULL DEFAULT 'openai_responses',
    base_url VARCHAR(500) NOT NULL,
    model VARCHAR(128) NOT NULL,
    encrypted_api_key TEXT NOT NULL,
    key_hint VARCHAR(32) NOT NULL,
    key_fingerprint VARCHAR(64) NOT NULL,
    verification_status VARCHAR(24) NOT NULL DEFAULT 'unverified',
    version INTEGER NOT NULL DEFAULT 1,
    last_verified_at TIMESTAMPTZ NULL,
    last_error TEXT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 13. AI 创作全局设置表（单例 id=1）
CREATE TABLE IF NOT EXISTS ai_settings (
    id INTEGER PRIMARY KEY DEFAULT 1,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    auto_generate BOOLEAN NOT NULL DEFAULT TRUE,
    provider VARCHAR(32) NOT NULL DEFAULT 'openai_responses',
    model VARCHAR(128) NOT NULL DEFAULT 'gpt-5.6-terra',
    base_url VARCHAR(500) NOT NULL DEFAULT 'https://api.openai.com/v1',
    bridge_url VARCHAR(500) NULL,
    prompt_template TEXT NULL,
    language VARCHAR(32) NOT NULL DEFAULT 'zh-CN',
    tone VARCHAR(64) NOT NULL DEFAULT '专业自然',
    reasoning_effort VARCHAR(16) NOT NULL DEFAULT 'medium',
    max_attempts INTEGER NOT NULL DEFAULT 3,
    max_output_tokens INTEGER NOT NULL DEFAULT 2500,
    request_timeout_seconds INTEGER NOT NULL DEFAULT 60,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 14. AI 功能点定义表
CREATE TABLE IF NOT EXISTS ai_features (
    id INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1000) PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    description TEXT NULL,
    base_prompt TEXT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 15. AI 提示词与 Skills 定义表
CREATE TABLE IF NOT EXISTS ai_skills (
    id INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1000) PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT NULL,
    instructions TEXT NOT NULL,
    output_schema JSONB NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    version INTEGER NOT NULL DEFAULT 1,
    remote_skill_id VARCHAR(128) NULL,
    remote_skill_version VARCHAR(64) NULL,
    source_type VARCHAR(16) NOT NULL DEFAULT 'custom',
    content_type VARCHAR(16) NOT NULL DEFAULT 'prompt',
    source_key VARCHAR(64) NULL UNIQUE,
    source_metadata JSONB NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ai_skills_active_type ON ai_skills (is_active, content_type);

-- 16. 监听账号作者长期画像表
CREATE TABLE IF NOT EXISTS ai_user_profiles (
    monitored_user_id INTEGER PRIMARY KEY REFERENCES monitored_users (id) ON DELETE CASCADE,
    identity_summary TEXT NOT NULL DEFAULT '',
    focus_summary TEXT NOT NULL DEFAULT '',
    relationship_summary TEXT NOT NULL DEFAULT '',
    recurring_topics JSONB NOT NULL DEFAULT '[]'::jsonb,
    evidence JSONB NOT NULL DEFAULT '[]'::jsonb,
    confidence DOUBLE PRECISION NOT NULL DEFAULT 0,
    version INTEGER NOT NULL DEFAULT 1,
    last_source_tweet_id BIGINT NULL REFERENCES tweets (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 17. QQ 开放平台机器人账号表（置于监听任务与推送表前以满足外键引用）
CREATE TABLE IF NOT EXISTS qq_bot_accounts (
    id SERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    app_id VARCHAR(64) NOT NULL UNIQUE,
    encrypted_app_secret TEXT NOT NULL,
    secret_hint VARCHAR(32) NOT NULL,
    secret_fingerprint VARCHAR(64) NOT NULL,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    verification_status VARCHAR(24) NOT NULL DEFAULT 'unverified',
    version INTEGER NOT NULL DEFAULT 1,
    last_verified_at TIMESTAMPTZ NULL,
    last_error TEXT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 18. AI 监听任务表
CREATE TABLE IF NOT EXISTS ai_listen_tasks (
    id BIGSERIAL PRIMARY KEY,
    owner_admin_id INTEGER NULL REFERENCES admins (id) ON DELETE SET NULL,
    name VARCHAR(100) NOT NULL,
    desired_state VARCHAR(16) NOT NULL DEFAULT 'paused',
    queue_hold_reason VARCHAR(64) NULL,
    all_monitored_users BOOLEAN NOT NULL DEFAULT FALSE,
    listen_mode VARCHAR(16) NOT NULL DEFAULT 'original',
    auto_publish_channels JSONB NOT NULL DEFAULT '[]'::jsonb,
    screenshot_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    qq_bot_id INTEGER NULL REFERENCES qq_bot_accounts (id) ON DELETE SET NULL,
    qq_group_openids JSONB NOT NULL DEFAULT '[]'::jsonb,
    feature_code VARCHAR(64) NOT NULL DEFAULT 'article_generation',
    config_version INTEGER NOT NULL DEFAULT 1,
    activated_at TIMESTAMPTZ NULL,
    effective_from TIMESTAMPTZ NULL,
    initial_sync_days INTEGER NOT NULL DEFAULT 0,
    initial_backfill_from TIMESTAMPTZ NULL,
    initial_backfill_to TIMESTAMPTZ NULL,
    archived_at TIMESTAMPTZ NULL,
    max_attempts_override INTEGER NULL,
    language_override VARCHAR(32) NULL,
    tone_override VARCHAR(64) NULL,
    max_output_tokens_override INTEGER NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ai_listen_tasks_state ON ai_listen_tasks (desired_state);

-- 19. AI 监听任务账号订阅关系表
CREATE TABLE IF NOT EXISTS ai_listen_task_subscriptions (
    id BIGSERIAL PRIMARY KEY,
    task_id BIGINT NOT NULL REFERENCES ai_listen_tasks (id) ON DELETE CASCADE,
    monitored_user_id INTEGER NOT NULL REFERENCES monitored_users (id) ON DELETE CASCADE,
    effective_from TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ai_listen_task_sub UNIQUE (task_id, monitored_user_id)
);
CREATE INDEX IF NOT EXISTS ix_ai_listen_task_sub_user ON ai_listen_task_subscriptions (monitored_user_id);

-- 20. AI 监听任务有序 Skills 关联表
CREATE TABLE IF NOT EXISTS ai_listen_task_skills (
    id BIGSERIAL PRIMARY KEY,
    task_id BIGINT NOT NULL REFERENCES ai_listen_tasks (id) ON DELETE CASCADE,
    skill_id INTEGER NOT NULL REFERENCES ai_skills (id) ON DELETE RESTRICT,
    priority INTEGER NOT NULL,
    CONSTRAINT uq_ai_listen_task_skill UNIQUE (task_id, skill_id)
);

-- 21. AI 监听任务历史回填记录表
CREATE TABLE IF NOT EXISTS ai_listen_task_backfills (
    id BIGSERIAL PRIMARY KEY,
    task_id BIGINT NOT NULL REFERENCES ai_listen_tasks (id) ON DELETE CASCADE,
    request_id VARCHAR(120) NOT NULL,
    from_at TIMESTAMPTZ NOT NULL,
    to_at TIMESTAMPTZ NOT NULL,
    config_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(16) NOT NULL DEFAULT 'pending',
    cursor_posted_at TIMESTAMPTZ NULL,
    cursor_tweet_id BIGINT NULL,
    scanned_count INTEGER NOT NULL DEFAULT 0,
    enqueued_count INTEGER NOT NULL DEFAULT 0,
    last_error TEXT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ai_listen_task_backfill_req UNIQUE (task_id, request_id)
);

-- 22. AI 草稿生成任务表
CREATE TABLE IF NOT EXISTS ai_generation_jobs (
    id BIGSERIAL PRIMARY KEY,
    source_tweet_id BIGINT NOT NULL REFERENCES tweets (id) ON DELETE CASCADE,
    listen_task_id BIGINT NULL REFERENCES ai_listen_tasks (id) ON DELETE SET NULL,
    trigger_type VARCHAR(24) NOT NULL DEFAULT 'manual',
    task_snapshot JSONB NULL,
    task_config_version INTEGER NULL,
    lifetime_attempts INTEGER NOT NULL DEFAULT 0,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    feature_code VARCHAR(64) NOT NULL DEFAULT 'article_generation',
    skill_id INTEGER NULL REFERENCES ai_skills (id) ON DELETE SET NULL,
    skill_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    skill_snapshot JSONB NOT NULL DEFAULT '[]'::jsonb,
    idempotency_key VARCHAR(191) NOT NULL UNIQUE,
    status VARCHAR(24) NOT NULL DEFAULT 'queued',
    provider VARCHAR(32) NOT NULL DEFAULT 'openai_responses',
    model VARCHAR(128) NOT NULL DEFAULT 'gpt-5.6-terra',
    attempts INTEGER NOT NULL DEFAULT 0,
    max_attempts INTEGER NOT NULL DEFAULT 3,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    lease_expires_at TIMESTAMPTZ NULL,
    claim_token VARCHAR(36) NULL,
    claimed_by VARCHAR(128) NULL,
    manual BOOLEAN NOT NULL DEFAULT FALSE,
    last_error TEXT NULL,
    request_snapshot JSONB NULL,
    response_snapshot JSONB NULL,
    prompt_hash VARCHAR(64) NULL,
    source_text_hash VARCHAR(64) NULL,
    started_at TIMESTAMPTZ NULL,
    completed_at TIMESTAMPTZ NULL,
    publish_outbox_initialized_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ai_job_listen_task_tweet UNIQUE (listen_task_id, source_tweet_id)
);
CREATE INDEX IF NOT EXISTS ix_ai_generation_jobs_due ON ai_generation_jobs (status, next_attempt_at);
CREATE INDEX IF NOT EXISTS ix_ai_generation_jobs_tweet ON ai_generation_jobs (source_tweet_id, created_at DESC);

-- 23. AI 监听任务生命周期事件表
CREATE TABLE IF NOT EXISTS ai_listen_task_events (
    id BIGSERIAL PRIMARY KEY,
    task_id BIGINT NOT NULL REFERENCES ai_listen_tasks (id) ON DELETE CASCADE,
    event_type VARCHAR(48) NOT NULL,
    job_id BIGINT NULL REFERENCES ai_generation_jobs (id) ON DELETE SET NULL,
    backfill_id BIGINT NULL REFERENCES ai_listen_task_backfills (id) ON DELETE SET NULL,
    summary VARCHAR(500) NOT NULL,
    details JSONB NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ai_listen_task_events_task ON ai_listen_task_events (task_id, created_at DESC);

-- 24. AI 生成任务单次尝试记录表
CREATE TABLE IF NOT EXISTS ai_generation_attempts (
    id BIGSERIAL PRIMARY KEY,
    job_id BIGINT NOT NULL REFERENCES ai_generation_jobs (id) ON DELETE CASCADE,
    lifetime_number INTEGER NOT NULL,
    round_number INTEGER NOT NULL DEFAULT 1,
    attempt_number INTEGER NOT NULL DEFAULT 1,
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ended_at TIMESTAMPTZ NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'running',
    error_type VARCHAR(100) NULL,
    error_summary TEXT NULL,
    duration_ms INTEGER NULL,
    provider VARCHAR(64) NULL,
    model_name VARCHAR(128) NULL,
    data_source_name VARCHAR(128) NULL,
    data_source_version INTEGER NULL,
    CONSTRAINT uq_ai_gen_attempt_lifetime UNIQUE (job_id, lifetime_number)
);

-- 25. 文章与 AI 草稿表
CREATE TABLE IF NOT EXISTS ai_drafts (
    id BIGSERIAL PRIMARY KEY,
    job_id BIGINT NULL UNIQUE REFERENCES ai_generation_jobs (id) ON DELETE CASCADE,
    source_tweet_id BIGINT NULL REFERENCES tweets (id) ON DELETE CASCADE,
    article_source VARCHAR(16) NOT NULL DEFAULT 'ai',
    title VARCHAR(300) NOT NULL,
    content TEXT NOT NULL,
    excerpt TEXT NULL,
    images JSONB NOT NULL DEFAULT '[]'::jsonb,
    publish_status VARCHAR(24) NOT NULL DEFAULT 'unpublished',
    publish_channel VARCHAR(16) NULL,
    publish_attempt_id VARCHAR(36) NULL,
    publish_error TEXT NULL,
    published_at TIMESTAMPTZ NULL,
    metadata JSONB NULL,
    revision INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ai_drafts_source_status ON ai_drafts (article_source, publish_status, created_at DESC);

-- 26. 文章发布历史尝试表
CREATE TABLE IF NOT EXISTS article_publish_attempts (
    attempt_id VARCHAR(36) PRIMARY KEY,
    article_id BIGINT NOT NULL REFERENCES ai_drafts (id) ON DELETE CASCADE,
    channel VARCHAR(16) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'queued',
    target_summary VARCHAR(1000) NOT NULL,
    delivery_count INTEGER NOT NULL DEFAULT 0,
    error TEXT NULL,
    reconciliation_result VARCHAR(24) NULL,
    reconciliation_note TEXT NULL,
    published_url VARCHAR(2048) NULL,
    reconciled_at TIMESTAMPTZ NULL,
    reconciled_by_admin_id INTEGER NULL,
    started_at TIMESTAMPTZ NULL,
    completed_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_article_publish_attempts_article ON article_publish_attempts (article_id, created_at DESC);

-- 27. AI 自动发布分发记录表
CREATE TABLE IF NOT EXISTS ai_publish_dispatches (
    id BIGSERIAL PRIMARY KEY,
    job_id BIGINT NOT NULL REFERENCES ai_generation_jobs (id) ON DELETE CASCADE,
    draft_id BIGINT NOT NULL REFERENCES ai_drafts (id) ON DELETE CASCADE,
    owner_admin_id INTEGER NULL REFERENCES admins (id) ON DELETE SET NULL,
    channel VARCHAR(16) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'pending',
    attempts INTEGER NOT NULL DEFAULT 0,
    rejection_attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    payload_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    article_publish_attempt_id VARCHAR(36) NULL,
    xhs_job_id VARCHAR(64) NULL UNIQUE,
    last_error TEXT NULL,
    reconciliation_result VARCHAR(24) NULL,
    reconciliation_note TEXT NULL,
    published_url VARCHAR(2048) NULL,
    reconciled_at TIMESTAMPTZ NULL,
    reconciled_by_admin_id INTEGER NULL,
    started_at TIMESTAMPTZ NULL,
    completed_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ai_publish_dispatch_job_channel UNIQUE (job_id, channel)
);
CREATE INDEX IF NOT EXISTS ix_ai_publish_dispatches_due ON ai_publish_dispatches (status, next_attempt_at);

-- 28. 小红书与浏览器任务持久结果表
CREATE TABLE IF NOT EXISTS browser_job_results (
    namespace VARCHAR(32) NOT NULL,
    job_id VARCHAR(64) NOT NULL,
    admin_id INTEGER NULL,
    fingerprint VARCHAR(128) NOT NULL,
    state VARCHAR(24) NOT NULL DEFAULT 'running',
    data JSONB NOT NULL DEFAULT '{}'::jsonb,
    error TEXT NULL,
    worker_id VARCHAR(128) NULL,
    lease_expires_at TIMESTAMPTZ NULL,
    next_recovery_at TIMESTAMPTZ NULL,
    callback_attempts INTEGER NOT NULL DEFAULT 0,
    next_callback_at TIMESTAMPTZ NULL,
    callback_delivered_at TIMESTAMPTZ NULL,
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (namespace, job_id)
);
CREATE INDEX IF NOT EXISTS ix_browser_job_results_callback ON browser_job_results (namespace, state, next_callback_at);

-- 29. 智能体文章创作对话表
CREATE TABLE IF NOT EXISTS agent_conversations (
    id VARCHAR(36) PRIMARY KEY,
    admin_id INTEGER NOT NULL REFERENCES admins (id) ON DELETE CASCADE,
    title VARCHAR(120) NOT NULL DEFAULT '新对话',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_agent_conversations_admin_updated ON agent_conversations (admin_id, updated_at DESC);

-- 30. 智能体对话消息轮次表
CREATE TABLE IF NOT EXISTS agent_turns (
    id VARCHAR(36) PRIMARY KEY,
    conversation_id VARCHAR(36) NOT NULL REFERENCES agent_conversations (id) ON DELETE CASCADE,
    request_id VARCHAR(36) NOT NULL,
    sequence INTEGER NOT NULL,
    content TEXT NOT NULL,
    skill_snapshot JSONB NOT NULL DEFAULT '[]'::jsonb,
    config_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(16) NOT NULL DEFAULT 'queued',
    attempts INTEGER NOT NULL DEFAULT 0,
    claim_token VARCHAR(36) NULL,
    lease_expires_at TIMESTAMPTZ NULL,
    reply TEXT NULL,
    article JSONB NULL,
    error VARCHAR(500) NULL,
    article_id BIGINT NULL REFERENCES ai_drafts (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_agent_turn_request UNIQUE (conversation_id, request_id),
    CONSTRAINT uq_agent_turn_sequence UNIQUE (conversation_id, sequence)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_agent_turn_active ON agent_turns (conversation_id) WHERE status IN ('queued', 'running');

-- 31. Agent 节点定义表
CREATE TABLE IF NOT EXISTS ai_agent_nodes (
    id INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 2000) PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT NULL,
    node_type VARCHAR(24) NOT NULL DEFAULT 'custom',
    skill_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 32. Agent 流程编排模板表
CREATE TABLE IF NOT EXISTS ai_agent_workflows (
    id INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 3000) PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 33. Agent 流程步骤顺序表
CREATE TABLE IF NOT EXISTS ai_agent_workflow_steps (
    id BIGSERIAL PRIMARY KEY,
    workflow_id INTEGER NOT NULL REFERENCES ai_agent_workflows (id) ON DELETE CASCADE,
    node_id INTEGER NOT NULL REFERENCES ai_agent_nodes (id) ON DELETE RESTRICT,
    position INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ai_agent_workflow_steps_position UNIQUE (workflow_id, position)
);

-- 34. Agent 流程运行实例表
CREATE TABLE IF NOT EXISTS agent_workflow_runs (
    id VARCHAR(36) PRIMARY KEY,
    admin_id INTEGER NOT NULL REFERENCES admins (id) ON DELETE CASCADE,
    request_id VARCHAR(36) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    workflow_id INTEGER NULL REFERENCES ai_agent_workflows (id) ON DELETE SET NULL,
    workflow_name VARCHAR(100) NOT NULL,
    workflow_version INTEGER NOT NULL,
    input_text TEXT NOT NULL,
    source_snapshot JSONB NULL,
    workflow_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    config_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(16) NOT NULL DEFAULT 'queued',
    current_position INTEGER NOT NULL DEFAULT 0,
    claim_token VARCHAR(36) NULL,
    lease_expires_at TIMESTAMPTZ NULL,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    error VARCHAR(500) NULL,
    article_id BIGINT NULL REFERENCES ai_drafts (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ NULL,
    CONSTRAINT uq_agent_workflow_run_request UNIQUE (admin_id, request_id)
);
CREATE INDEX IF NOT EXISTS ix_agent_workflow_runs_due ON agent_workflow_runs (status, next_attempt_at);

-- 35. Agent 流程单步执行记录表
CREATE TABLE IF NOT EXISTS agent_workflow_step_runs (
    run_id VARCHAR(36) NOT NULL REFERENCES agent_workflow_runs (id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    node_name VARCHAR(100) NOT NULL,
    node_type VARCHAR(24) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'pending',
    attempts INTEGER NOT NULL DEFAULT 0,
    output JSONB NULL,
    usage JSONB NULL,
    error VARCHAR(500) NULL,
    started_at TIMESTAMPTZ NULL,
    completed_at TIMESTAMPTZ NULL,
    PRIMARY KEY (run_id, position)
);

-- 36. AI 提示词自动生成记录表
CREATE TABLE IF NOT EXISTS prompt_generations (
    id VARCHAR(36) PRIMARY KEY,
    admin_id INTEGER NOT NULL REFERENCES admins (id) ON DELETE CASCADE,
    request_id VARCHAR(36) NOT NULL,
    requirement TEXT NOT NULL,
    config_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(16) NOT NULL DEFAULT 'queued',
    result JSONB NULL,
    error VARCHAR(500) NULL,
    claim_token VARCHAR(36) NULL,
    lease_expires_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_prompt_generation_request UNIQUE (admin_id, request_id)
);
CREATE INDEX IF NOT EXISTS ix_prompt_generations_due ON prompt_generations (status, created_at);

-- 37. QQ 机器人已加入群列表
CREATE TABLE IF NOT EXISTS qq_joined_groups (
    id SERIAL PRIMARY KEY,
    bot_id INTEGER NOT NULL REFERENCES qq_bot_accounts (id) ON DELETE CASCADE,
    app_id VARCHAR(64) NOT NULL,
    group_openid VARCHAR(128) NOT NULL,
    group_name VARCHAR(128) NULL,
    is_joined BOOLEAN NOT NULL DEFAULT TRUE,
    last_event_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_qq_joined_group UNIQUE (bot_id, app_id, group_openid)
);

-- 38. QQ 群通知推送目标表
CREATE TABLE IF NOT EXISTS qq_notification_targets (
    id SERIAL PRIMARY KEY,
    bot_id INTEGER NOT NULL REFERENCES qq_bot_accounts (id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    group_openid VARCHAR(128) NOT NULL,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    all_monitored_users BOOLEAN NOT NULL DEFAULT FALSE,
    listen_mode VARCHAR(16) NOT NULL DEFAULT 'all',
    initial_sync_days INTEGER NULL,
    message_template TEXT NOT NULL,
    template_variables JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_qq_notification_target UNIQUE (bot_id, group_openid)
);

-- 39. QQ 群目标与监听账号订阅关系表
CREATE TABLE IF NOT EXISTS qq_target_subscriptions (
    target_id INTEGER NOT NULL REFERENCES qq_notification_targets (id) ON DELETE CASCADE,
    monitored_user_id INTEGER NOT NULL REFERENCES monitored_users (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (target_id, monitored_user_id)
);

-- 40. QQ 定时消息任务表
CREATE TABLE IF NOT EXISTS qq_scheduled_tasks (
    id SERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    message TEXT NOT NULL,
    frequency VARCHAR(16) NOT NULL,
    interval_value INTEGER NOT NULL DEFAULT 1,
    run_time VARCHAR(8) NOT NULL DEFAULT '09:00:00',
    weekdays VARCHAR(32) NOT NULL DEFAULT '',
    month_day INTEGER NULL,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    next_run_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_run_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 41. QQ 定时任务关联机器人表
CREATE TABLE IF NOT EXISTS qq_scheduled_task_bots (
    task_id INTEGER NOT NULL REFERENCES qq_scheduled_tasks (id) ON DELETE CASCADE,
    bot_id INTEGER NOT NULL REFERENCES qq_bot_accounts (id) ON DELETE CASCADE,
    PRIMARY KEY (task_id, bot_id)
);

-- 42. QQ 定时任务关联目标群表
CREATE TABLE IF NOT EXISTS qq_scheduled_task_groups (
    task_id INTEGER NOT NULL REFERENCES qq_scheduled_tasks (id) ON DELETE CASCADE,
    bot_id INTEGER NOT NULL REFERENCES qq_bot_accounts (id) ON DELETE CASCADE,
    group_openid VARCHAR(128) NOT NULL,
    PRIMARY KEY (task_id, bot_id, group_openid)
);

-- 43. QQ 消息投递 Outbox 表
CREATE TABLE IF NOT EXISTS qq_deliveries (
    id BIGSERIAL PRIMARY KEY,
    task_id INTEGER NULL REFERENCES qq_scheduled_tasks (id) ON DELETE SET NULL,
    target_id INTEGER NULL REFERENCES qq_notification_targets (id) ON DELETE SET NULL,
    source_tweet_id BIGINT NULL REFERENCES tweets (id) ON DELETE SET NULL,
    article_id BIGINT NULL REFERENCES ai_drafts (id) ON DELETE SET NULL,
    article_publish_attempt_id VARCHAR(36) NULL,
    sequence INTEGER NULL,
    media_path VARCHAR(1000) NULL,
    kind VARCHAR(24) NOT NULL DEFAULT 'tweet',
    idempotency_key VARCHAR(191) NOT NULL UNIQUE,
    bot_name VARCHAR(100) NOT NULL,
    bot_app_id VARCHAR(64) NOT NULL,
    bot_version INTEGER NOT NULL DEFAULT 1,
    target_name VARCHAR(100) NOT NULL,
    group_openid VARCHAR(128) NOT NULL,
    message_body TEXT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'queued',
    attempts INTEGER NOT NULL DEFAULT 0,
    max_attempts INTEGER NOT NULL DEFAULT 3,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    lease_expires_at TIMESTAMPTZ NULL,
    claim_token VARCHAR(36) NULL,
    claimed_by VARCHAR(128) NULL,
    provider_message_id VARCHAR(128) NULL,
    last_error TEXT NULL,
    started_at TIMESTAMPTZ NULL,
    completed_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_qq_deliveries_due ON qq_deliveries (status, next_attempt_at);
CREATE INDEX IF NOT EXISTS ix_qq_deliveries_target_created ON qq_deliveries (target_id, created_at DESC);

-- 44. QQ 消息占位符定义表
CREATE TABLE IF NOT EXISTS qq_placeholders (
    id SERIAL PRIMARY KEY,
    placeholder VARCHAR(66) NOT NULL UNIQUE,
    source_field VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 45. QQ 消息模板表
CREATE TABLE IF NOT EXISTS qq_message_templates (
    id SERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    message_template TEXT NOT NULL,
    template_variables JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
