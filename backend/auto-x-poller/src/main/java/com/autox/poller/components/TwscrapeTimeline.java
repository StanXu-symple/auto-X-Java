package com.autox.poller.components;

import com.autox.common.enums.TweetTypeEnum;
import com.autox.poller.components.XDataSourceClient.FetchedTweetItem;
import com.autox.poller.components.XDataSourceClient.FetchedTweetPage;
import com.autox.poller.components.XDataSourceClient.TimelineFetchRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.autox.poller.components.TwscrapeClientImpl.invalid;
import static com.autox.poller.constant.TwscrapeConstants.*;

/** 单页解析器：只遍历时间线条目，不递归收集引用、推荐及转推中的原作者。 */
final class TwscrapeTimeline {
    private final TimelineFetchRequest request;
    private final Map<String, FetchedTweetItem> items = new LinkedHashMap<>();
    private String newest;
    private String cursor;
    private boolean reachedBoundary;
    private boolean hasEntries;
    private boolean recognized;

    private TwscrapeTimeline(TimelineFetchRequest request) {
        this.request = request;
    }

    static FetchedTweetPage parse(JsonNode user, TimelineFetchRequest request) {
        JsonNode instructions = user.at("/timeline_v2/timeline/instructions");
        if (!instructions.isArray()) instructions = user.at("/timeline/timeline/instructions");
        if (!instructions.isArray()) throw invalid("时间线缺少指令列表，请检查账号可见性和接口结构");
        TwscrapeTimeline page = new TwscrapeTimeline(request);
        for (JsonNode instruction : instructions) page.readInstruction(instruction);
        if (!page.recognized && !instructions.isEmpty()) throw invalid("无法识别时间线指令");
        if (page.reachedBoundary || !page.hasEntries) page.cursor = null;
        if (page.cursor != null && page.cursor.equals(request.getPaginationToken())) {
            throw invalid("时间线返回重复游标，未推进同步位置");
        }
        return FetchedTweetPage.builder().httpStatus(200).tweets(List.copyOf(page.items.values()))
                .newestId(page.newest).nextToken(page.cursor).build();
    }

    private void readInstruction(JsonNode instruction) {
        if (instruction.path("entries").isArray()) {
            recognized = true;
            for (JsonNode entry : instruction.path("entries")) readEntry(entry, false);
        }
        if (instruction.hasNonNull("entry")) {
            recognized = true;
            readEntry(instruction.path("entry"), "TimelinePinEntry".equals(instruction.path("type").asText()));
        }
        if (instruction.path("moduleItems").isArray()) {
            recognized = true;
            readModule(instruction.path("moduleItems"));
        }
        if ("TimelineTerminateTimeline".equals(instruction.path("type").asText())) recognized = true;
    }

    private void readEntry(JsonNode entry, boolean pinned) {
        JsonNode content = entry.path("content");
        if ("Bottom".equals(content.path("cursorType").asText())) {
            cursor = content.path("value").asText("");
            if (cursor.isBlank()) throw invalid("时间线分页游标为空");
            return;
        }
        if (content.has("items")) readModule(content.path("items"));
        if (content.has("itemContent")) {
            boolean old = readItem(content.path("itemContent"));
            // 置顶帖可能早于同步窗口，不能据此截断后续正常分页。
            if (!pinned) {
                hasEntries = true;
                reachedBoundary |= old;
            }
        } else if (entry.path("entryId").asText().startsWith("tweet-")) {
            throw invalid("推文条目缺少内容");
        }
    }

    private void readModule(JsonNode module) {
        // 对话按父帖到回复排列。只用末条判断边界，避免旧父帖截断仍有新回复的分页。
        boolean lastIsOld = false;
        for (JsonNode part : module) {
            hasEntries = true;
            lastIsOld = readItem(part.at("/item/itemContent"));
        }
        reachedBoundary |= lastIsOld;
    }

    private boolean readItem(JsonNode content) {
        if (content.hasNonNull("promotedMetadata")) return false;
        if (!content.has("tweet_results") && !"TimelineTweet".equals(content.path("itemType").asText())) return false;
        JsonNode tweet = content.at("/tweet_results/result");
        if (tweet.has("tweet")) tweet = tweet.path("tweet");
        String type = tweet.path("__typename").asText();
        if ("TweetTombstone".equals(type) || "TweetUnavailable".equals(type)) return false;
        JsonNode data = tweet.path("legacy");
        String author = data.path("user_id_str").asText(tweet.at("/core/user_results/result/rest_id").asText(""));
        String id = tweet.path("rest_id").asText(data.path("id_str").asText(""));
        if (author.isBlank() || !NUMERIC_ID.matcher(id).matches()) throw invalid("推文缺少作者或数字 ID");
        if (!author.equals(request.getXUserId())) return false;
        Instant posted;
        try {
            posted = CREATED_AT.parse(data.path("created_at").asText(), Instant::from);
        } catch (DateTimeParseException ex) {
            throw invalid("无法解析推文发布时间");
        }
        if (request.getSinceId() != null && compare(id, request.getSinceId()) <= 0) return true;
        if (request.getStartTime() != null && posted.isBefore(request.getStartTime())) return true;
        // 被用户过滤掉的回复和转推也已扫描，避免每轮重复翻读相同页面。
        if (newest == null || compare(id, newest) > 0) newest = id;
        TweetTypeEnum kind = TweetTypeEnum.ORIGINAL;
        if (data.hasNonNull("retweeted_status_result")) kind = TweetTypeEnum.RETWEET;
        else if (data.hasNonNull("in_reply_to_status_id_str")) kind = TweetTypeEnum.REPLY;
        if (kind == TweetTypeEnum.REPLY && !request.isIncludeReplies()) return false;
        if (kind == TweetTypeEnum.RETWEET && !request.isIncludeRetweets()) return false;
        String text = tweet.at("/note_tweet/note_tweet_results/result/text").asText(data.path("full_text").asText(null));
        if (text == null) throw invalid("推文缺少正文");
        items.putIfAbsent(id, FetchedTweetItem.builder().tweetId(id).authorId(author).postedAt(posted)
                .text(text).tweetType(kind.getCode()).lang(data.path("lang").asText(null))
                .conversationId(data.path("conversation_id_str").asText(null))
                .likeCount(data.path("favorite_count").asInt()).retweetCount(data.path("retweet_count").asInt())
                .replyCount(data.path("reply_count").asInt()).quoteCount(data.path("quote_count").asInt())
                .bookmarkCount(data.path("bookmark_count").asInt()).impressionCount(tweet.at("/views/count").asLong())
                .entitiesJson(data.hasNonNull("entities") ? data.get("entities").toString() : null)
                .attachmentsJson(data.hasNonNull("extended_entities") ? data.get("extended_entities").toString() : null)
                .referencedTweetsJson(references(data)).rawPayloadJson(tweet.toString()).build());
        return false;
    }

    private static String references(JsonNode data) {
        var refs = JsonNodeFactory.instance.arrayNode();
        String repost = data.at("/retweeted_status_result/result/rest_id").asText(null);
        if (repost != null) refs.addObject().put("type", "retweeted").put("id", repost);
        if (data.hasNonNull("in_reply_to_status_id_str")) {
            refs.addObject().put("type", "replied_to").put("id", data.get("in_reply_to_status_id_str").asText());
        }
        if (data.hasNonNull("quoted_status_id_str")) {
            refs.addObject().put("type", "quoted").put("id", data.get("quoted_status_id_str").asText());
        }
        return refs.isEmpty() ? null : refs.toString();
    }

    private static int compare(String a, String b) {
        return a.length() == b.length() ? a.compareTo(b) : Integer.compare(a.length(), b.length());
    }
}
