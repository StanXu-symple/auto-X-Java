package com.autox.poller.components;

import com.autox.common.components.JsonComponent;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.poller.components.XDataSourceClient.TimelineFetchRequest;
import com.autox.poller.config.TwscrapeProperties;
import com.autox.poller.exception.XQueryException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 仅用模拟传输与合成数据验证查询协议，不读取真实账号凭据。 */
class TwscrapeClientImplTest {
    private static final String COOKIE = "{\"auth_token\":\"test-only\",\"ct0\":\"csrf\"}";
    private static final String BOTTOM = "{\"content\":{\"cursorType\":\"Bottom\",\"value\":\"next\"}}";
    private final HttpClient http = mock(HttpClient.class);
    private final TwscrapeProperties config = new TwscrapeProperties();
    private final TwscrapeClientImpl client = new TwscrapeClientImpl(new JsonComponent(new ObjectMapper()), config, http);

    @SuppressWarnings("unchecked")
    private void respond(int status, String body) throws Exception {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        when(response.headers()).thenReturn(HttpHeaders.of(Map.of("x-rate-limit-reset", List.of("1900000000")), (k, v) -> true));
        when(http.send(any(), any(HttpResponse.BodyHandler.class))).thenReturn(response);
    }

    private HttpRequest sent() throws Exception {
        var capture = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(capture.capture(), any());
        return capture.getValue();
    }

    private TimelineFetchRequest request() {
        return TimelineFetchRequest.builder().xUserId("7").maxResults(20).sinceId("100").build();
    }

    private String item(int id, int author, String extra) {
        return """
                {"content":{"itemContent":{"tweet_results":{"result":{"rest_id":"%d","legacy":{
                "user_id_str":"%d","created_at":"Wed Oct 10 20:19:24 +0000 2018","full_text":"正文"%s}}}}}}
                """.formatted(id, author, extra);
    }

    private String timeline(String entries) {
        return """
                {"data":{"user":{"result":{"timeline_v2":{"timeline":{"instructions":[
                {"type":"TimelinePinEntry","entry":%s},{"entries":[%s]}]}}}}}}
                """.formatted(item(1, 7, ""), entries);
    }

    @Test
    void resolvesRealUserWithConfigurableQuery() throws Exception {
        config.setUserQueryId("other-id");
        respond(200, "{\"data\":{\"user\":{\"result\":{\"rest_id\":\"7\",\"core\":{\"name\":\"昵称\"}}}}}");
        var user = client.resolveUserByUsername(COOKIE, "example");
        assertEquals("7", user.getXUserId());
        assertEquals("昵称", user.getDisplayName());
        var req = sent();
        assertEquals("/i/api/graphql/other-id/UserByScreenName", req.uri().getPath());
        assertFalse(req.uri().toString().contains("test-only"));
        assertEquals("csrf", req.headers().firstValue("x-csrf-token").orElseThrow());
    }

    @Test
    void filtersWithoutLosingCursorOrHighWater() throws Exception {
        respond(200, timeline(String.join(",", item(120, 7, ""), item(120, 7, ""), item(150, 8, ""),
                item(130, 7, ",\"in_reply_to_status_id_str\":\"9\""), item(140, 7, ",\"retweeted_status_result\":{}"), BOTTOM)));
        var page = client.fetchUserTimeline(COOKIE, request());
        assertEquals(1, page.getTweets().size());
        assertEquals("正文", page.getTweets().get(0).getText());
        assertEquals("140", page.getNewestId());
        assertEquals("next", page.getNextToken());
        assertTrue(sent().uri().getPath().endsWith("/UserTweets"));
    }

    @Test
    void stopsAtBoundaryAndPassesCursor() throws Exception {
        respond(200, timeline(item(100, 7, "") + "," + BOTTOM));
        var request = request();
        request.setIncludeReplies(true);
        request.setPaginationToken("a+b");
        var page = client.fetchUserTimeline(COOKIE, request);
        assertNull(page.getNextToken());
        assertTrue(page.getTweets().isEmpty());
        var uri = sent().uri();
        assertTrue(uri.getPath().endsWith("/UserTweetsAndReplies"));
        assertTrue(uri.getQuery().contains("a+b"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "<html>", "{\"errors\":[{\"code\":123,\"message\":\"test-only\"}]}"})
    void malformedResponseIsNotEmptySuccess(String body) throws Exception {
        respond(200, body);
        var ex = assertThrows(BusinessException.class, () -> client.fetchUserTimeline(COOKIE, request()));
        assertEquals(ErrorCodeEnum.UPSTREAM_ERROR, ex.getErrorCode());
        assertFalse(ex.getMessage().contains("test-only"));
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 404, 429})
    void distinguishesErrors(int status) throws Exception {
        respond(status, "test-only");
        var ex = assertThrows(XQueryException.class, () -> client.verifyCredential(COOKIE));
        assertEquals(status, ex.getHttpStatus());
        assertEquals(switch (status) {
            case 404 -> ErrorCodeEnum.UPSTREAM_ERROR;
            case 429 -> ErrorCodeEnum.RATE_LIMITED;
            default -> ErrorCodeEnum.UNAUTHORIZED;
        }, ex.getErrorCode());
        if (status == 429) assertEquals(Instant.ofEpochSecond(1900000000), ex.getResetAt());
        assertFalse(ex.getMessage().contains("test-only"));
    }

    @Test
    void invalidCookiesNeverLeaveClient() {
        assertThrows(BusinessException.class, () -> client.verifyCredential("{\"auth_token\":null,\"ct0\":\"csrf\"}"));
        verifyNoInteractions(http);
    }

    @Test
    void duplicateCursorFailsInsteadOfLooping() throws Exception {
        respond(200, timeline(item(120, 7, "") + "," + BOTTOM));
        var request = request();
        request.setPaginationToken("next");
        assertThrows(BusinessException.class, () -> client.fetchUserTimeline(COOKIE, request));
    }

    @ParameterizedTest
    @ValueSource(ints = {99, 120})
    void conversationUsesLastTweetForBoundary(int reply) throws Exception {
        String parent = item(50, 7, "").replace("\"content\"", "\"item\"");
        String child = item(reply, 7, ",\"in_reply_to_status_id_str\":\"50\"").replace("\"content\"", "\"item\"");
        respond(200, timeline("{\"content\":{\"items\":[" + parent + "," + child + "]}}," + BOTTOM));
        var request = request();
        request.setIncludeReplies(true);
        var page = client.fetchUserTimeline(COOKIE, request);
        assertEquals(reply > 100 ? "next" : null, page.getNextToken());
        assertEquals(reply > 100 ? 1 : 0, page.getTweets().size());
    }
}
