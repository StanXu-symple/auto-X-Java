package com.autox.skill.constant;

import java.util.List;
import java.util.Map;

/**
 * AI 提示词、GitHub Skills 与监听任务常量类
 */
public final class SkillConstants {

    public static final String SCREENSHOT_ENABLED = "screenshot_enabled";

    private SkillConstants() {
    }

    /**
     * 默认功能点编码：文章理解与创作
     */
    public static final String DEFAULT_FEATURE_CODE = "article_generation";

    /**
     * 默认模型标识
     */
    public static final String DEFAULT_AI_MODEL = "gpt-5.6-terra";

    /**
     * 默认 OpenAI 兼容网关地址
     */
    public static final String DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1";

    /**
     * 默认模型协议标识
     */
    public static final String PROTOCOL_OPENAI_RESPONSES = "openai_responses";

    /**
     * 监听任务队列挂起原因：配置变更后等待管理员处理旧快照排队任务
     */
    public static final String HOLD_REASON_AWAITING_QUEUE_DECISION = "awaiting_queue_decision";

    /**
     * GitHub API 基础地址
     */
    public static final String GITHUB_API_BASE = "https://api.github.com";

    /**
     * GitHub 源码归档 ZIP 下载地址模板
     */
    public static final String GITHUB_CODELOAD_ZIP_TEMPLATE = "https://codeload.github.com/%s/%s/zip/%s";

    /**
     * Skill 包本地持久化目录名
     */
    public static final String SKILL_BUNDLE_SUB_DIR = "skill-bundles";

    /**
     * Skill 定义主文件名
     */
    public static final String SKILL_MARKDOWN_FILENAME = "SKILL.md";

    /**
     * 内置功能点种子数据
     */
    public static final Map<String, Object> BUILTIN_FEATURE = Map.of(
            "id", 1,
            "code", DEFAULT_FEATURE_CODE,
            "name", "文章理解与创作",
            "description", "结合作者长期画像、近期动态和指定 Skills，生成理解作者主要思想的文章。",
            "base_prompt", "先理解作者是谁、其稳定立场与专业背景，再分析近期动态之间的主题关联、注意力变化和持续关注对象。"
                    + "写作必须忠于证据，区分稳定画像、近期趋势与单条观点；不要把推测写成事实。文章应体现作者的主要思想，而不是只改写当前一条动态。"
    );

    /**
     * 系统首次启动幂等初始化的 3 条内置提示词
     */
    public static final List<Map<String, Object>> BUILTIN_SKILLS = List.of(
            Map.of(
                    "id", 1,
                    "name", "观点提炼",
                    "description", "从原帖提炼核心观点，生成可继续编辑的中文草稿。",
                    "instructions", "准确提炼原帖的核心观点与依据，保留不确定性，不虚构事实。输出适合中文读者的独立草稿，并明确区分原帖事实与作者评论。"
            ),
            Map.of(
                    "id", 2,
                    "name", "中文短帖",
                    "description", "将原帖改写为简洁自然的中文社交媒体草稿。",
                    "instructions", "将信息改写为自然、简洁、有上下文的中文短帖。避免夸大、诱导互动和未经来源支持的断言。"
            ),
            Map.of(
                    "id", 3,
                    "name", "线程拆分",
                    "description", "把复杂原帖拆解为结构清晰的线程草稿。",
                    "instructions", "把原帖内容拆成由浅入深的短段落，第一段说明价值，后续逐点展开。不要补造材料；在线程编号和段落边界上保持清晰。"
            )
    );
}
