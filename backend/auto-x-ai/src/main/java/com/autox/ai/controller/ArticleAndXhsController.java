package com.autox.ai.controller;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.service.ArticlePublishService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.api.vo.XhsVerificationVO;
import com.autox.common.components.AdminContextComponent;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.MessageVO;
import com.autox.common.vo.PaginatedVO;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Auto-X 文章管理、多渠道发布对账与小红书管理台入口控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX)
public class ArticleAndXhsController {

    private final ArticlePublishService articleService;
    private final AdminContextComponent adminContext;

    public ArticleAndXhsController(ArticlePublishService articleService,
                                   AdminContextComponent adminContext) {
        this.articleService = articleService;
        this.adminContext = adminContext;
    }

    @GetMapping({"/articles", "/articles/"})
    public PaginatedVO<AiResponsesVO.ArticleVO> queryArticles(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "article_source", required = false) String articleSource,
            @RequestParam(name = "publish_status", required = false) String publishStatus) {
        return articleService.listArticles(page, pageSize, keyword, articleSource, publishStatus);
    }

    @PostMapping({"/articles", "/articles/"})
    public AiResponsesVO.ArticleVO addUserArticle(@Valid @RequestBody AiRequestsDTO.ArticleCreateDTO body) {
        return articleService.createUserArticle(body);
    }

    @PatchMapping("/articles/{id}")
    public AiResponsesVO.ArticleVO modifyArticle(@PathVariable("id") Long id,
                                                 @RequestBody AiRequestsDTO.ArticleUpdateDTO body) {
        return articleService.updateArticle(id, body);
    }

    @DeleteMapping("/articles/{id}")
    public MessageVO removeArticle(@PathVariable("id") Long id) {
        articleService.deleteArticle(id);
        return MessageVO.of("文章已删除");
    }

    @PostMapping(value = "/articles/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadArticleMedia(@RequestParam("files") List<MultipartFile> files) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return articleService.uploadArticleImages(adminId, files);
    }

    @GetMapping("/articles/images/{adminId}/{fileName:.+}")
    public ResponseEntity<byte[]> readArticleImage(@PathVariable("adminId") String adminId,
                                                   @PathVariable("fileName") String fileName) {
        try {
            Path path = articleService.resolveArticleImagePath(adminId + "/" + fileName);
            byte[] bytes = Files.readAllBytes(path);
            MediaType mediaType = fileName.toLowerCase().endsWith(".png")
                    ? MediaType.IMAGE_PNG
                    : MediaType.IMAGE_JPEG;
            return ResponseEntity.ok().contentType(mediaType).body(bytes);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "读取文章配图文件失败");
        }
    }

    @PostMapping("/articles/{id}/publish")
    public AiResponsesVO.ArticlePublishResultVO publishArticle(
            @PathVariable("id") Long id,
            @Valid @RequestBody AiRequestsDTO.ArticlePublishDTO body) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return articleService.publishArticleManually(adminId, id, body);
    }

    @GetMapping("/articles/{id}/publish-history")
    public PaginatedVO<AiResponsesVO.ArticlePublishHistoryVO> queryPublishHistory(
            @PathVariable("id") Long id,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize) {
        return articleService.listArticlePublishHistory(id, page, pageSize);
    }

    @PostMapping("/ai/publish-dispatches/{id}/retry")
    public AiResponsesVO.AutoPublishDispatchVO retryDispatch(@PathVariable("id") Long id) {
        return articleService.retryAutoPublishDispatch(id);
    }

    @PostMapping("/ai/publish-dispatches/{id}/reconcile")
    public AiResponsesVO.AutoPublishDispatchVO reconcileDispatch(
            @PathVariable("id") Long id,
            @Valid @RequestBody AiRequestsDTO.PublishReconcileDTO body) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return articleService.reconcileUncertainDispatch(adminId, id, body);
    }

    @GetMapping("/xhs/status")
    public Map<String, Object> queryXhsStatus() {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return articleService.getXhsStatus(adminId);
    }

    @PostMapping("/xhs/login")
    public Map<String, Object> saveXhsCookie(@Valid @RequestBody AiRequestsDTO.XhsLoginDTO body) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return articleService.saveXhsLogin(adminId, body);
    }

    @PostMapping(value = "/xhs/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadXhsMedia(@RequestParam("files") List<MultipartFile> files) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return articleService.uploadXhsImages(adminId, files);
    }

    @PostMapping("/xhs/posts")
    public Map<String, Object> publishXhsNote(@Valid @RequestBody AiRequestsDTO.XhsDirectPostDTO body) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return articleService.publishDirectXhsNote(adminId, body);
    }

    @GetMapping("/xhs/verification")
    public XhsVerificationVO pollXhsVerification(@RequestParam(name = "version", required = false) String version) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return articleService.getXhsVerification(adminId, version);
    }
}
