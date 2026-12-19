-- 存量监听任务默认不截图，重复启动时保留用户设置。
ALTER TABLE ai_listen_tasks ADD COLUMN IF NOT EXISTS screenshot_enabled BOOLEAN NOT NULL DEFAULT FALSE;
