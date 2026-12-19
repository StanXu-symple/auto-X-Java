package com.autox.server;

import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.common.dto.NewTweetsIngestedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 主后端 Spring 容器装配与零循环依赖冒烟测试
 * 说明：严禁引入内存数据库，通过 Hikari initialization-fail-timeout=-1 在无外部依赖环境下验证全部
 * Controller、Service、MyBatis Mapper XML、OpenFeign 客户端与事件监听器的完整装配与无环性
 */
@SpringBootTest(
        classes = AutoXServerApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.cloud.nacos.discovery.enabled=false",
                "spring.cloud.nacos.config.enabled=false",
                "autox.bootstrap.seed-enabled=false",
                "autox.poller.scheduler-enabled=false",
                "autox.ai.scheduler-enabled=false",
                "autox.qq.scheduler-enabled=false",
                "spring.sql.init.mode=never",
                "spring.datasource.hikari.initialization-fail-timeout=-1"
        }
)
class AutoXServerContextSmokeTest {

    @Test
    void contextLoadsWithoutCircularDependencies(ApplicationContext applicationContext) {
        assertNotNull(applicationContext.getBean("monitoredUserServiceImpl"));
        assertNotNull(applicationContext.getBean("qqChannelServiceImpl"));
        assertNotNull(applicationContext.getBean("qqTweetNotificationHandlerImpl"));
        assertNotNull(applicationContext.getBean("aiListenTweetHandlerImpl"));
        assertNotNull(applicationContext.getBean("aiGenerationServiceImpl"));

        IngestedTweetEventDTO sample = new IngestedTweetEventDTO();
        sample.setTweetId("1900123456789");
        NewTweetsIngestedEvent event = new NewTweetsIngestedEvent(List.of(sample));
        assertEquals(1, event.getTweets().size());
        assertEquals("1900123456789", event.getTweets().get(0).getTweetId());
    }
}
