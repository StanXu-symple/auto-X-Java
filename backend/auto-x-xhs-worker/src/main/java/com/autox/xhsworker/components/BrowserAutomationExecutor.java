package com.autox.xhsworker.components;

import com.autox.api.vo.XhsVerificationVO;
import com.autox.xhsworker.dto.XTweetCaptureResultDTO;
import com.autox.xhsworker.dto.XhsPublishExecutionResultDTO;

import java.nio.file.Path;
import java.util.List;

/**
 * 浏览器自动化执行器核心组件接口（面向接口编程）
 * <p>
 * 统一封装 Playwright 持久化浏览器上下文池管理、小红书登录态 Cookie 注入、
 * 创作者中心图文笔记自动发布、安全扫码验证二维码采集以及 X 公开原帖 DOM 校验截图能力。
 */
public interface BrowserAutomationExecutor {

    /**
     * 检查底层 Playwright 驱动与目标浏览器内核二进制文件是否已就绪安装
     *
     * @return true 表示浏览器运行时可用，false 表示缺失或不可执行
     */
    boolean verifyRuntimeInstalled();

    /**
     * 为指定管理员的持久化浏览器资料目录注入并保存小红书登录 Cookie（a1 与 web_session）
     *
     * @param adminId          管理员主键 ID
     * @param a1Cookie         解密后的 a1 Cookie 明文
     * @param webSessionCookie 解密后的 web_session Cookie 明文
     * @param cookieVersion    数据库凭据版本号
     */
    void saveLoginCookies(int adminId, String a1Cookie, String webSessionCookie, int cookieVersion);

    /**
     * 在指定管理员的持久化浏览器上下文中执行小红书创作者中心图文笔记发布
     *
     * @param adminId          管理员主键 ID
     * @param a1Cookie         解密后的 a1 Cookie 明文
     * @param webSessionCookie 解密后的 web_session Cookie 明文
     * @param cookieVersion    数据库凭据版本号
     * @param title            笔记标题
     * @param content          笔记正文
     * @param imagePaths       已落盘的本地临时图片文件路径列表
     * @return 发布执行结果元数据
     */
    XhsPublishExecutionResultDTO publishImageNote(int adminId,
                                                  String a1Cookie,
                                                  String webSessionCookie,
                                                  int cookieVersion,
                                                  String title,
                                                  String content,
                                                  List<Path> imagePaths);

    /**
     * 在独立临时标签页中打开指定 X（Twitter）公开原帖，完成作者/链接/正文 DOM 防串帖校验后截取 `<article>` PNG
     *
     * @param tweetId            推文状态 ID
     * @param username           期望的作者用户名（不含 @）
     * @param expectedText       期望匹配的推文正文
     * @param expectedMediaCount 期望至少加载完成的媒体附件数量
     * @return 原帖截图字节、SHA-256 摘要与 PNG 宽高元数据
     */
    XTweetCaptureResultDTO capturePublicXTweet(String tweetId,
                                               String username,
                                               String expectedText,
                                               int expectedMediaCount);

    /**
     * 获取指定管理员在当前发布流程中触发的小红书安全扫码验证二维码
     *
     * @param adminId       管理员主键 ID
     * @param clientVersion 调用方已持有的二维码版本号（若与当前一致则省略 Base64 图片以节省带宽）
     * @return 安全验证二维码状态与可选图片数据
     */
    XhsVerificationVO getVerificationQr(int adminId, String clientVersion);

    /**
     * 回收指定管理员的内存持久化浏览器会话实例（保留磁盘用户配置目录，若当前正忙则抛出冲突异常）
     *
     * @param adminId 管理员主键 ID
     * @return true 表示存在活跃上下文并已成功关闭，false 表示当前未驻留该管理员的浏览器实例
     */
    boolean recycleAdminContext(int adminId);
}
