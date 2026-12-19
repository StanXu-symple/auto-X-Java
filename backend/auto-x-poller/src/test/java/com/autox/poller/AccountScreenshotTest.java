package com.autox.poller;

import com.autox.common.dto.NewTweetsIngestedEvent;
import com.autox.poller.components.XDataSourceClient;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.enums.PollTriggerEnum;
import com.autox.poller.mapper.MonitoredUserMapper;
import com.autox.poller.mapper.PollingLogMapper;
import com.autox.poller.mapper.TweetMapper;
import com.autox.poller.service.TweetService;
import com.autox.poller.service.XSourceCredentialService;
import com.autox.poller.service.impl.MonitoredUserServiceImpl;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;

import static org.mockito.Mockito.*;

/** 采集账号独立控制截图，不依赖下游创作任务。 */
class AccountScreenshotTest {
    @ParameterizedTest
    @CsvSource({"true,1,false,1", "false,1,false,0", ",1,false,0", "true,0,false,0", "true,1,true,1"})
    void screenshotOnlyForNewTweets(Boolean enabled, int inserted, boolean queueFailure, int expected) {
        TweetMapper tweets = mock(TweetMapper.class);
        TweetService service = mock(TweetService.class);
        XSourceCredentialService credentials = mock(XSourceCredentialService.class);
        XDataSourceClient client = mock(XDataSourceClient.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        MonitoredUserServiceImpl poller = new MonitoredUserServiceImpl(mock(MonitoredUserMapper.class),
                tweets, service, mock(PollingLogMapper.class), null, credentials, events, Runnable::run);
        MonitoredUserEntity account = new MonitoredUserEntity();
        account.setId(1);
        account.setXUserId("42");
        account.setUsername("sample");
        account.setScreenshotEnabled(enabled);
        when(credentials.resolveActiveClientContext()).thenReturn(
                new XSourceCredentialService.ActiveXClientContext(null, client, "test"));
        var item = XDataSourceClient.FetchedTweetItem.builder().tweetId("123").build();
        when(client.fetchUserTimeline(eq("test"), any())).thenReturn(
                XDataSourceClient.FetchedTweetPage.builder().httpStatus(200).tweets(List.of(item)).build());
        when(tweets.insertTweetIdempotent(any())).thenReturn(inserted);
        if (queueFailure) {
            doThrow(new IllegalStateException("截图队列不可用")).when(service).enqueueScreenshotIfAbsent(any(), any());
        }
        poller.executePollForAccount(account, PollTriggerEnum.SCHEDULED);
        verify(tweets).insertTweetIdempotent(any());
        verify(service, times(expected)).enqueueScreenshotIfAbsent(argThat(t -> "123".equals(t.getTweetId())), eq("sample"));
        verify(events, times(inserted)).publishEvent(any(NewTweetsIngestedEvent.class));
    }
}
