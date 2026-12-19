package com.autox.ai;

import com.autox.ai.entity.AiDraftEntity;
import com.autox.ai.entity.AiPublishDispatchEntity;
import com.autox.ai.mapper.AiDraftArticleMapper;
import com.autox.ai.mapper.ArticlePublishMapper;
import com.autox.ai.service.impl.ArticlePublishServiceImpl;
import com.autox.common.components.JsonComponent;
import com.autox.qq.service.QqChannelService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

/** 验证调度器重复扫描与投递事务失败时不会创建新的发布标识。 */
class QqDispatchTest {
    private final ArticlePublishMapper mapper = mock(ArticlePublishMapper.class);
    private final QqChannelService qq = mock(QqChannelService.class);
    private final PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
    private final TransactionStatus transaction = mock(TransactionStatus.class);
    private final ArticlePublishServiceImpl service;

    QqDispatchTest() {
        AiDraftArticleMapper drafts = mock(AiDraftArticleMapper.class);
        AiDraftEntity draft = new AiDraftEntity();
        draft.setId(9L);
        when(drafts.selectById(9L)).thenReturn(draft);
        AiPublishDispatchEntity dispatch = new AiPublishDispatchEntity();
        dispatch.setId(1L);
        dispatch.setDraftId(9L);
        dispatch.setChannel("qq");
        dispatch.setPayloadSnapshot("{\"qq_bot_id\":2,\"qq_group_openids\":[\"group\"]}");
        when(mapper.selectDueDispatches(any(), anyInt())).thenReturn(List.of(dispatch));
        when(manager.getTransaction(any())).thenReturn(transaction);
        service = new ArticlePublishServiceImpl(drafts, mapper, null, null, null, qq, null, null, null,
                new JsonComponent(new ObjectMapper()), new TransactionTemplate(manager));
    }

    @Test
    void staleScanCannotEnqueueTwice() {
        when(mapper.markQqEnqueued(eq(1L), anyString(), any())).thenReturn(1, 0);
        service.processDueAutoPublishDispatches();
        service.processDueAutoPublishDispatches();
        ArgumentCaptor<String> ids = ArgumentCaptor.forClass(String.class);
        verify(mapper, times(2)).markQqEnqueued(eq(1L), ids.capture(), any());
        assertEquals(ids.getAllValues().get(0), ids.getValue());
        verify(qq).enqueueArticlePublishDeliveries(9L, ids.getValue(), 2, List.of("group"), null, null);
    }

    @Test
    void enqueueFailureRollsBackDispatch() {
        when(mapper.markQqEnqueued(eq(1L), anyString(), any())).thenReturn(1);
        when(qq.enqueueArticlePublishDeliveries(any(), any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("模拟投递写入失败"));
        service.processDueAutoPublishDispatches();
        verify(manager).rollback(transaction);
        verify(manager, never()).commit(any());
    }
}
