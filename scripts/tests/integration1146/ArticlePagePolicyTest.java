package com.aeonlab.toolkit;

import com.aeonlab.toolkit.hooks.items.articleads.ArticlePagePolicy;



public class ArticlePagePolicyTest {
    static void acceptsArticleLinksAndLegacyQueryForm() {
        assertTrue(ArticlePagePolicy.isArticleUrl("https://mp.weixin.qq.com/s/article-key"));
        assertTrue(ArticlePagePolicy.isArticleUrl("https://mp.weixin.qq.com/s?__biz=example&mid=1#comment"));
        assertTrue(ArticlePagePolicy.isArticleUrl("https://MP.WEIXIN.QQ.COM:443/s/key"));
    }
    static void rejectsLookalikeHostsAndUserInfo() {
        assertFalse(ArticlePagePolicy.isArticleUrl("https://mp.weixin.qq.com.example.org/s/key"));
        assertFalse(ArticlePagePolicy.isArticleUrl("https://example.org/s?next=https://mp.weixin.qq.com/s/key"));
        assertFalse(ArticlePagePolicy.isArticleUrl("https://user@mp.weixin.qq.com/s/key"));
    }
    static void rejectsNonArticlePages() {
        assertFalse(ArticlePagePolicy.isArticleUrl("https://mp.weixin.qq.com/mp/profile_ext"));
        assertFalse(ArticlePagePolicy.isArticleUrl("https://mp.weixin.qq.com/something"));
        assertFalse(ArticlePagePolicy.isArticleUrl("https://mp.weixin.qq.com/"));
    }
    static void rejectsOtherSchemesAndNonDefaultPorts() {
        assertFalse(ArticlePagePolicy.isArticleUrl("javascript:alert(1)"));
        assertFalse(ArticlePagePolicy.isArticleUrl("file:///s"));
        assertFalse(ArticlePagePolicy.isArticleUrl("https://mp.weixin.qq.com:8443/s/key"));
    }
    static void handlesMissingAndMalformedValues() {
        assertFalse(ArticlePagePolicy.isArticleUrl(null));
        assertFalse(ArticlePagePolicy.isArticleUrl(""));
        assertFalse(ArticlePagePolicy.isArticleUrl("https://mp.weixin.qq.com/s/%broken"));
        assertFalse(ArticlePagePolicy.isArticleUrl("https://mp.weixin.qq.com/%73/key"));
    }
    static void assertTrue(boolean ok) { if (!ok) throw new AssertionError(); }
    static void assertFalse(boolean ok) { assertTrue(!ok); }
    public static void main(String[] args) {
        acceptsArticleLinksAndLegacyQueryForm();
        rejectsLookalikeHostsAndUserInfo();
        rejectsNonArticlePages();
        rejectsOtherSchemesAndNonDefaultPorts();
        handlesMissingAndMalformedValues();
        System.out.println("Article policy passed");
    }
}
