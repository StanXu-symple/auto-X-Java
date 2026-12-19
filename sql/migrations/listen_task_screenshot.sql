-- 已有数据库请在升级主服务前执行，存量监听任务默认不截图。
ALTER TABLE ai_listen_tasks ADD COLUMN IF NOT EXISTS screenshot_enabled BOOLEAN NOT NULL DEFAULT FALSE;
