package com.autox.auth.components;

/**
 * 密码单向安全哈希接口（面向接口编程）
 */
public interface PasswordHasher {

    /**
     * 对明文密码进行安全哈希编码
     */
    String hash(String rawPassword);

    /**
     * 校验明文密码与数据库哈希值是否匹配
     */
    boolean matches(String rawPassword, String encodedHash);
}
