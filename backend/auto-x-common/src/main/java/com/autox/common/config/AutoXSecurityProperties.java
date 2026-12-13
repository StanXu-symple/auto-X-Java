package com.autox.common.config;

import com.autox.common.constant.AuthConstants;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Auto-X 安全、初始管理员与本地文件存储目录配置属性类
 */
@Data
@ConfigurationProperties(prefix = "autox.security")
public class AutoXSecurityProperties {

    /**
     * 管理员会话 JWT 签名密钥（至少 32 字符）
     */
    private String jwtSecretKey = "autox-default-jwt-secret-key-please-change-in-production-2026";

    /**
     * 数据库敏感凭据 AES-256-GCM 加密主密钥（至少 32 字符）
     */
    private String tokenEncryptionKey = "autox-default-token-encryption-key-change-in-prod-2026";

    /**
     * 服务间 OpenFeign 内部调用共享认证密钥
     */
    private String internalServiceToken = "autox-internal-service-shared-token-2026";

    /**
     * 首次启动自动初始化的管理员用户名
     */
    private String adminUsername = AuthConstants.DEFAULT_ADMIN_USERNAME;

    /**
     * 首次启动自动初始化的管理员初始密码
     */
    private String adminPassword = "Admin@AutoX2026!";

    /**
     * 会话有效时长（秒）
     */
    private long sessionTtlSeconds = AuthConstants.DEFAULT_SESSION_TTL_SECONDS;

    /**
     * 本地持久化媒体文件根目录（存放文章上传图片、原帖截图、GitHub Skills 包与小红书验证二维码）
     */
    private String storageRootDir = "./data/autox-storage";
}
