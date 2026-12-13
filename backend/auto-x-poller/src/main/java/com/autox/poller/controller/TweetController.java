package com.autox.poller.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.service.TweetService;
import com.autox.poller.vo.TweetVO;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

/**
 * Auto-X 采集内容流与原帖截图读取控制器
 */
@RestController
@RequestMapping({
        ApiPathConstants.API_V1_PREFIX + "/tweets",
        ApiPathConstants.API_V1_PREFIX + "/posts"
})
public class TweetController {

    private final TweetService tweetService;

    public TweetController(TweetService tweetService) {
        this.tweetService = tweetService;
    }

    @GetMapping
    public PaginatedVO<TweetVO> queryTweets(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "tweet_type", required = false) String tweetType,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "monitored_user_id", required = false) Integer monitoredUserId,
            @RequestParam(name = "posted_after", required = false) String postedAfter,
            @RequestParam(name = "posted_before", required = false) String postedBefore) {
        return tweetService.listTweets(
                page,
                pageSize,
                tweetType,
                search,
                monitoredUserId,
                parseOptionalInstant(postedAfter),
                parseOptionalInstant(postedBefore)
        );
    }

    @GetMapping("/{tweetId}")
    public TweetVO queryTweetById(@PathVariable("tweetId") String tweetId) {
        return tweetService.getByTweetId(tweetId);
    }

    @GetMapping(value = "/{tweetId}/screenshot", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> loadTweetScreenshot(@PathVariable("tweetId") String tweetId) {
        try {
            Path pngPath = tweetService.getScreenshotFilePath(tweetId);
            byte[] content = Files.readAllBytes(pngPath);
            return ResponseEntity.ok()
                    .contentType(MediaType.IMAGE_PNG)
                    .body(content);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "读取原帖截图文件失败");
        }
    }

    @PostMapping("/{tweetId}/screenshot")
    public TweetVO.TweetScreenshotVO requestTweetScreenshot(@PathVariable("tweetId") String tweetId) {
        return tweetService.enqueueOrRetryScreenshot(tweetId);
    }

    private Instant parseOptionalInstant(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(text.trim());
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "时间格式不合法: " + text);
        }
    }
}
