package com.autox.ai;

import com.autox.ai.entity.AiGenerationJobEntity;
import com.autox.ai.mapper.AiGenerationJobMapper;
import com.autox.ai.service.impl.AiGenerationServiceImpl;
import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.poller.entity.TweetEntity;
import com.autox.poller.service.TweetService;
import com.autox.skill.constant.SkillConstants;
import com.autox.skill.entity.AiListenTaskEntity;
import com.autox.skill.entity.AiListenTaskSubEntities.BackfillEntity;
import com.autox.skill.entity.AiSettingEntity;
import com.autox.skill.entity.AiSkillEntity;
import com.autox.skill.service.AiListenTaskService;
import com.autox.skill.service.AiSkillService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

/** 验证截图只跟随新入队的监听任务，历史回填使用提交时的开关。 */
@ExtendWith(MockitoExtension.class)
class ListenScreenshotTest {
    @Mock AiGenerationJobMapper jobs;
    @Mock AiSkillService skills;
    @Mock AiListenTaskService tasks;
    @Mock TweetService tweets;
    @Mock CredentialCipherComponent cipher;
    @Spy JsonComponent json = new JsonComponent(new ObjectMapper());
    @InjectMocks AiGenerationServiceImpl service;
    private final AiListenTaskEntity task = new AiListenTaskEntity();
    private final TweetEntity tweet = new TweetEntity();

    @BeforeEach
    void prepare() {
        AiSettingEntity setting = new AiSettingEntity();
        setting.setEnabled(true);
        setting.setAutoGenerate(true);
        setting.setMaxAttempts(3);
        when(skills.getAiSettingEntity()).thenReturn(setting);
        task.setId(1L);
        task.setListenMode("original");
        task.setAllMonitoredUsers(true);
        tweet.setId(2L);
        AiSkillEntity skill = new AiSkillEntity();
        skill.setId(3);
        when(tasks.listTaskOrderedSkillIds(1L)).thenReturn(List.of(3));
        when(skills.resolveActiveSkillsInOrder(List.of(3))).thenReturn(List.of(skill));
    }

    @ParameterizedTest
    @CsvSource({"true,1,1", "false,1,0", "true,0,0"})
    void newTweets(boolean enabled, int inserted, int expected) {
        task.setScreenshotEnabled(enabled);
        when(tasks.listActiveEnabledTasks()).thenReturn(List.of(task));
        when(tweets.getEntityByDbId(2L)).thenReturn(tweet);
        when(jobs.insertJobIdempotent(any())).thenReturn(inserted);
        service.enqueueListenTaskJobsForNewTweets(List.of(
                IngestedTweetEventDTO.builder().tweetDbId(2L).tweetType("original").build(),
                IngestedTweetEventDTO.builder().tweetDbId(4L).tweetType("reply").build()));
        verify(tweets, never()).getEntityByDbId(4L);
        verify(tweets, times(expected)).enqueueScreenshotIfAbsent(tweet);
        verifySnapshot(enabled);
    }

    @ParameterizedTest
    @CsvSource({"true,1", "false,0", ",0"})
    void backfill(Boolean frozen, int expected) {
        task.setScreenshotEnabled(expected == 0);
        BackfillEntity bf = new BackfillEntity();
        bf.setTaskId(1L);
        bf.setConfigSnapshot(frozen == null ? "{}" : "{\"screenshot_enabled\":" + frozen + "}");
        when(tasks.listPendingBackfillEntities(3)).thenReturn(List.of(bf));
        when(tasks.getTaskEntityOrNull(1L)).thenReturn(task);
        when(tweets.listByUsersAndTimeRange(null, "original", null, null, 200)).thenReturn(List.of(tweet));
        when(jobs.insertJobIdempotent(any())).thenReturn(1);
        service.processPendingBackfills();
        assertEquals(1, bf.getEnqueuedCount());
        verify(tweets, times(expected)).enqueueScreenshotIfAbsent(tweet);
        verifySnapshot(expected == 1);
    }

    private void verifySnapshot(boolean enabled) {
        ArgumentCaptor<AiGenerationJobEntity> job = ArgumentCaptor.forClass(AiGenerationJobEntity.class);
        verify(jobs).insertJobIdempotent(job.capture());
        assertEquals(enabled, json.toMapOrEmpty(job.getValue().getTaskSnapshot()).get(SkillConstants.SCREENSHOT_ENABLED));
    }
}
