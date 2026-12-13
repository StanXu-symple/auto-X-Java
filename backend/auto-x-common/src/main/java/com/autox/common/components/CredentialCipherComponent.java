package com.autox.common.components;

import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.constant.CommonConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 敏感凭据加解密与摘要脱敏组件
 * 核心算法：基于服务端密钥派生 256 位 AES 密钥，采用 AES-256-GCM 认证加密保存 X Token、AI API Key、QQ AppSecret 与小红书 Cookie。
 * 每次加密随机生成 12 字节 IV，密文格式为：v1.<Base64Url(IV + Ciphertext + AuthTag)>
 */
@Component
public class CredentialCipherComponent {

    private static final String AES_ALGO = "AES";
    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String SHA_256_ALGO = "SHA-256";
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;

    private final AutoXSecurityProperties securityProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public CredentialCipherComponent(AutoXSecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
    }

    /**
     * 使用服务端主密钥加密敏感明文
     *
     * @param plaintext 明文凭据字符串
     * @return 带版本前缀的 Base64URL 安全密文
     */
    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "待加密凭据不能为空");
        }
        try {
            byte[] keyBytes = deriveAes256Key(securityProperties.getTokenEncryptionKey());
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyBytes, AES_ALGO),
                    new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);

            return CommonConstants.CIPHER_VERSION_PREFIX
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(combined);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "敏感凭据加密失败");
        }
    }

    /**
     * 解密持久化在数据库中的敏感凭据密文
     *
     * @param ciphertext 数据库保存的密文字符串
     * @return 原始明文字符串
     */
    public String decrypt(String ciphertext) {
        if (ciphertext == null || !ciphertext.startsWith(CommonConstants.CIPHER_VERSION_PREFIX)) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "凭据密文格式不合法或已损坏");
        }
        try {
            String encoded = ciphertext.substring(CommonConstants.CIPHER_VERSION_PREFIX.length());
            byte[] combined = Base64.getUrlDecoder().decode(encoded);
            if (combined.length <= GCM_IV_LENGTH_BYTES) {
                throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "凭据密文长度异常");
            }
            byte[] iv = Arrays.copyOfRange(combined, 0, GCM_IV_LENGTH_BYTES);
            byte[] encryptedBytes = Arrays.copyOfRange(combined, GCM_IV_LENGTH_BYTES, combined.length);

            byte[] keyBytes = deriveAes256Key(securityProperties.getTokenEncryptionKey());
            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, AES_ALGO),
                    new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));

            byte[] plainBytes = cipher.doFinal(encryptedBytes);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "敏感凭据解密校验失败，请检查服务端加密密钥配置");
        }
    }

    /**
     * 计算凭据的 SHA-256 十六进制指纹，用于变更比对与去重审计（不泄露明文）
     */
    public String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance(SHA_256_ALGO);
            byte[] hash = digest.digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "计算 SHA-256 摘要失败");
        }
    }

    /**
     * 生成页面安全展示用的脱敏尾号提示（如 ••••••••abcd）
     */
    public String maskSecretHint(String secret) {
        if (secret == null || secret.isBlank()) {
            return CommonConstants.MASK_PREFIX;
        }
        String trimmed = secret.trim();
        if (trimmed.length() <= 4) {
            return CommonConstants.MASK_PREFIX;
        }
        return CommonConstants.MASK_PREFIX + trimmed.substring(trimmed.length() - 4);
    }

    private byte[] deriveAes256Key(String rawKey) throws Exception {
        if (rawKey == null || rawKey.trim().length() < 16) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "服务端凭据加密密钥长度不足，请配置至少 32 位随机密钥");
        }
        MessageDigest digest = MessageDigest.getInstance(SHA_256_ALGO);
        return digest.digest(rawKey.trim().getBytes(StandardCharsets.UTF_8));
    }
}
