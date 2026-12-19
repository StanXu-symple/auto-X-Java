package com.autox.poller.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 允许通过配置中心独立更新 X 查询标识，禁止配置携带凭据的请求域名。 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "auto-x.twscrape")
public class TwscrapeProperties {
    private String userQueryId = "AMIBMjtxEEATh4z8V9GtRg";
    private String tweetsQueryId = "D6z-FJI2pKuwEeYYxVIGbg";
    private String repliesQueryId = "FmuxExUC21Xn_C2NwtX5sQ";
}
