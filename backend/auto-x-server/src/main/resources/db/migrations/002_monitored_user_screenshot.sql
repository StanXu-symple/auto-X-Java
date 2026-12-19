-- 截图按采集账号独立配置，不能从可能覆盖全部账号的创作任务推断授权。
ALTER TABLE monitored_users ADD COLUMN IF NOT EXISTS screenshot_enabled BOOLEAN NOT NULL DEFAULT FALSE;
-- 移除旧版误放在创作任务上的开关，不影响历史任务快照和已有截图。
ALTER TABLE ai_listen_tasks DROP COLUMN IF EXISTS screenshot_enabled;
