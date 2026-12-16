package com.personalsite.blog.article.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcerptGeneratorTest {

    @Test
    void generatesPlainTextExcerptFromMarkdown() {
        String markdown = "# 标题\n\n正文包含 **加粗** 和 [链接文字](https://example.com)。\n"
                + "![图片说明](https://example.com/a.png)\n"
                + "```java\nint x = 1;\n```\n"
                + "> 引用行\n- 列表项\n";
        String excerpt = ExcerptGenerator.generate(markdown, "fallback");
        assertFalse(excerpt.contains("#"));
        assertFalse(excerpt.contains("**"));
        assertFalse(excerpt.contains("]("));
        assertFalse(excerpt.contains("```"));
        assertFalse(excerpt.contains("int x"));
        assertTrue(excerpt.contains("标题"));
        assertTrue(excerpt.contains("加粗"));
        assertTrue(excerpt.contains("链接文字"));
        assertTrue(excerpt.contains("图片说明"));
        assertTrue(excerpt.contains("引用行"));
        assertTrue(excerpt.contains("列表项"));
        assertFalse(excerpt.contains("  "), "whitespace is collapsed");
        assertTrue(excerpt.codePointCount(0, excerpt.length()) <= 200, "bounded excerpt length");
    }

    @Test
    void fallsBackToTitleWhenMarkdownHasNoPlainText() {
        String excerpt = ExcerptGenerator.generate("```\ncode only\n```", "文章标题");
        assertEquals("文章标题", excerpt);
        assertEquals("文章标题", ExcerptGenerator.generate(null, "文章标题"));
        assertEquals("文章标题", ExcerptGenerator.generate("   ", "文章标题"));
    }

    @Test
    void truncatesLongExcerptWithCodePointSafeEllipsis() {
        String longText = "中".repeat(400);
        String excerpt = ExcerptGenerator.generate(longText, "fallback");
        assertEquals(200, excerpt.codePointCount(0, excerpt.length()));
        assertTrue(excerpt.endsWith("…"));
        assertTrue(excerpt.startsWith("中"));
    }
}
