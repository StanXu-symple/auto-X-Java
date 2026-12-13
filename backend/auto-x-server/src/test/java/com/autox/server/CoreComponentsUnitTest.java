package com.autox.server;

import com.autox.auth.components.Argon2PasswordHasherImpl;
import com.autox.auth.components.JwtSessionTokenComponent;
import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.config.JacksonGlobalConfig;
import com.autox.common.dto.AdminPrincipal;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.TweetEntity;
import com.autox.qq.components.QqScheduleCalculatorComponent;
import com.autox.qq.components.QqTemplateRendererComponent;
import com.autox.qq.components.TencentQqOpenApiClientImpl;
import com.autox.qq.entity.QqPlaceholderEntity;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Auto-X 核心安全组件、序列化协议、模板渲染与定时调度算法单元测试
 * 说明：不使用任何内存数据库，专注验证核心无状态算法与协议契约准确性
 */
class CoreComponentsUnitTest {

    @Test
    void shouldEncryptAndDecryptWithAes256Gcm() {
        AutoXSecurityProperties props = new AutoXSecurityProperties();
        props.setTokenEncryptionKey("unit-test-encryption-secret-key-at-least-32-chars!");
        CredentialCipherComponent cipher = new CredentialCipherComponent(props);

        String plain = "sk-live-secret-openai-token-987654";
        String encrypted1 = cipher.encrypt(plain);
        String encrypted2 = cipher.encrypt(plain);

        assertNotEquals(encrypted1, encrypted2, "随机 IV 应使每次加密密文不同");
        assertEquals(plain, cipher.decrypt(encrypted1));
        assertEquals("••••••••7654", cipher.maskSecretHint(plain));
        assertEquals(64, cipher.sha256Hex(plain).length());
    }

    @Test
    void shouldHashAndVerifyArgon2idAndJwtToken() {
        Argon2PasswordHasherImpl hasher = new Argon2PasswordHasherImpl();
        String hash = hasher.hash("StrongAdminPass#2026");
        assertTrue(hash.startsWith("$argon2id$"));
        assertTrue(hasher.matches("StrongAdminPass#2026", hash));
        assertFalse(hasher.matches("WrongPassword", hash));

        AutoXSecurityProperties props = new AutoXSecurityProperties();
        props.setJwtSecretKey("unit-test-jwt-signing-secret-key-minimum-32-chars!");
        JwtSessionTokenComponent jwt = new JwtSessionTokenComponent(props);

        Instant now = Instant.now();
        String token = jwt.generateToken(7, "admin", "sid-123", "jti-456", now, now.plusSeconds(3600));
        AdminPrincipal principal = jwt.parseAndValidate(token);
        assertEquals(7, principal.getId());
        assertEquals("admin", principal.getUsername());
        assertEquals("sid-123", principal.getSessionId());
        assertEquals("jti-456", principal.getTokenJti());
    }

    @Test
    void shouldRenderQqTemplateAndVerifyEd25519Webhook() {
        QqTemplateRendererComponent renderer = new QqTemplateRendererComponent();
        QqPlaceholderEntity p1 = new QqPlaceholderEntity();
        p1.setPlaceholder("{username}");
        p1.setSourceField("username");
        QqPlaceholderEntity p2 = new QqPlaceholderEntity();
        p2.setPlaceholder("{text}");
        p2.setSourceField("text");
        QqPlaceholderEntity p3 = new QqPlaceholderEntity();
        p3.setPlaceholder("{url}");
        p3.setSourceField("url");

        List<QqPlaceholderEntity> placeholders = List.of(p1, p2, p3);
        renderer.validateTemplate("【{tag}】@{username}: {text} -> {url}", Map.of("tag", "快讯"), placeholders);

        TweetEntity tweet = new TweetEntity();
        tweet.setTweetId("1900123456789");
        tweet.setText("Hello Java 17!");
        MonitoredUserEntity user = new MonitoredUserEntity();
        user.setUsername("openai");

        String msg = renderer.renderTweetNotification(
                "【{tag}】@{username}: {text} -> {url}",
                Map.of("tag", "快讯"),
                placeholders,
                tweet,
                user,
                "AI群"
        );
        assertEquals("【快讯】@openai: Hello Java 17! -> https://x.com/openai/status/1900123456789", msg);

        JsonComponent json = new JsonComponent(JacksonGlobalConfig.createSnakeCaseUtcMapper());
        TencentQqOpenApiClientImpl qqClient = new TencentQqOpenApiClientImpl(json);
        String sig = qqClient.signWebhookVerification("qq-app-secret-demo", "1700000000", "plain_tok_123");
        assertTrue(qqClient.verifyWebhookEventSignature("qq-app-secret-demo", sig, "1700000000", "plain_tok_123"));
        assertFalse(qqClient.verifyWebhookEventSignature("wrong-secret", sig, "1700000000", "plain_tok_123"));
    }

    @Test
    void shouldComputeQqNextScheduleAndSnakeCaseJson() {
        QqScheduleCalculatorComponent calc = new QqScheduleCalculatorComponent();
        Instant base = Instant.parse("2026-10-22T01:00:00Z");
        Instant nextMin = calc.computeNextRunAt("minutely", 5, "09:00:00", List.of(), null, base);
        assertEquals(base.plusSeconds(300), nextMin);

        JsonComponent json = new JsonComponent(JacksonGlobalConfig.createSnakeCaseUtcMapper());
        PaginatedVO<String> page = PaginatedVO.of(List.of("a", "b"), 17, 1, 15);
        String serialized = json.toJson(page);
        assertTrue(serialized.contains("\"page_size\":15"));
        assertTrue(serialized.contains("\"pages\":2"));
    }
}
