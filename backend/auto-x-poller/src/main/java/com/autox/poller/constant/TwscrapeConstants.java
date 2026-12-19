package com.autox.poller.constant;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

/** X 网页端查询协议常量，功能开关参照 twscrape 的用户与时间线查询定义。 */
public final class TwscrapeConstants {
    private TwscrapeConstants() {}

    public static final String X_WEB_PUBLIC_BEARER =
            "AAAAAAAAAAAAAAAAAAAAANRILgAAAAAAnNwIzUejRCOuH5E6I8xnZz4puTs%3D1Zv7ttfk8LF81IUq16cHjhLTvJu4FA33AGWWjCpTnA";
    public static final String BASE = "https://x.com/i/api/graphql/";
    public static final String USER = "UserByScreenName";
    public static final String POSTS = "UserTweets";
    public static final String REPLIES = "UserTweetsAndReplies";
    public static final String PROBE_USER = "X";
    public static final String LEGACY_PREFIX = "tw_";
    public static final String CSRF = "x-csrf-token";
    public static final String AUTH_TYPE = "x-twitter-auth-type";
    public static final String ACTIVE_USER = "x-twitter-active-user";
    public static final String RESET = "x-rate-limit-reset";
    public static final Duration TIMEOUT = Duration.ofSeconds(20);
    public static final Pattern COOKIE_VALUE = Pattern.compile("[a-zA-Z0-9._~%+=/-]+");
    public static final Pattern QUERY_ID = Pattern.compile("[a-zA-Z0-9_-]+");
    public static final Pattern NUMERIC_ID = Pattern.compile("[0-9]+");
    public static final DateTimeFormatter CREATED_AT = DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss Z yyyy", Locale.ENGLISH);
    private static final String FEATURE_JSON = """
            {
              "articles_preview_enabled": true,
              "c9s_tweet_anatomy_moderator_badge_enabled": true,
              "communities_web_enable_tweet_community_results_fetch": true,
              "creator_subscriptions_quote_tweet_preview_enabled": false,
              "creator_subscriptions_tweet_preview_api_enabled": true,
              "freedom_of_speech_not_reach_fetch_enabled": true,
              "graphql_is_translatable_rweb_tweet_is_translatable_enabled": true,
              "longform_notetweets_consumption_enabled": true,
              "longform_notetweets_inline_media_enabled": true,
              "longform_notetweets_rich_text_read_enabled": true,
              "responsive_web_edit_tweet_api_enabled": true,
              "responsive_web_enhance_cards_enabled": false,
              "responsive_web_graphql_exclude_directive_enabled": true,
              "responsive_web_graphql_skip_user_profile_image_extensions_enabled": false,
              "responsive_web_grok_community_note_auto_translation_is_enabled": false,
              "responsive_web_graphql_timeline_navigation_enabled": true,
              "responsive_web_grok_imagine_annotation_enabled": false,
              "responsive_web_media_download_video_enabled": false,
              "responsive_web_profile_redirect_enabled": true,
              "responsive_web_twitter_article_tweet_consumption_enabled": true,
              "rweb_tipjar_consumption_enabled": true,
              "rweb_video_timestamps_enabled": true,
              "standardized_nudges_misinfo": true,
              "tweet_awards_web_tipping_enabled": false,
              "tweet_with_visibility_results_prefer_gql_limited_actions_policy_enabled": true,
              "tweet_with_visibility_results_prefer_gql_media_interstitial_enabled": false,
              "tweetypie_unmention_optimization_enabled": true,
              "verified_phone_label_enabled": false,
              "view_counts_everywhere_api_enabled": true,
              "responsive_web_grok_analyze_button_fetch_trends_enabled": false,
              "premium_content_api_read_enabled": false,
              "profile_label_improvements_pcf_label_in_post_enabled": false,
              "responsive_web_grok_share_attachment_enabled": false,
              "responsive_web_grok_analyze_post_followups_enabled": false,
              "responsive_web_grok_image_annotation_enabled": false,
              "responsive_web_grok_analysis_button_from_backend": false,
              "responsive_web_jetfuel_frame": false,
              "rweb_video_screen_enabled": true,
              "responsive_web_grok_show_grok_translated_post": true,
              "highlights_tweets_tab_ui_enabled": true,
              "hidden_profile_likes_enabled": true,
              "hidden_profile_subscriptions_enabled": true,
              "subscriptions_verification_info_verified_since_enabled": true,
              "subscriptions_verification_info_is_identity_verified_enabled": false,
              "responsive_web_twitter_article_notes_tab_enabled": false,
              "subscriptions_feature_can_gift_premium": false
            }
            """;
    public static final String FEATURES = FEATURE_JSON.replaceAll("\\s+", "");
}
