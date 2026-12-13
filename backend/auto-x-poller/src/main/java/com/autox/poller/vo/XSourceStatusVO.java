package com.autox.poller.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * X 数据源与凭据完整状态响应 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class XSourceStatusVO {

    private String activeProvider;

    private XCredentialStatusVO officialApi;

    private TwscrapeCredentialStatusVO twscrape;

    private Instant updatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class XCredentialStatusVO {
        private boolean configured;
        private String tokenHint;
        private String acquisitionMethod;
        private String verificationStatus;
        private Instant lastVerifiedAt;
        private String lastError;
        private Instant updatedAt;
        private Integer version;
        private boolean cacheActive;
        private int cacheTtlSeconds;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TwscrapeCredentialStatusVO {
        private boolean configured;
        private String accountHint;
        private String verificationStatus;
        private Instant lastVerifiedAt;
        private String lastError;
        private Instant updatedAt;
        private Integer version;
        private boolean cacheActive;
        private int cacheTtlSeconds;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CredentialTestResultVO {
        private boolean valid;
        private String verificationStatus;
        private String message;
        private Instant checkedAt;
    }
}
