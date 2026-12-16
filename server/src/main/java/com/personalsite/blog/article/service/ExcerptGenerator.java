package com.personalsite.blog.article.service;

import java.util.regex.Pattern;

/**
 * Generates a deterministic plain-text excerpt from Markdown when the editor leaves the excerpt
 * empty. Markdown syntax and fenced code are stripped; whitespace is collapsed and the result is
 * capped well below the 300-character manual excerpt limit.
 */
public final class ExcerptGenerator {

    private static final int MAX_LENGTH = 200;
    private static final Pattern FENCED_CODE = Pattern.compile("(?s)```.*?```|~~~.*?~~~");
    private static final Pattern FENCE_LINE = Pattern.compile("(?m)^\\s*(```|~~~).*$");
    private static final Pattern IMAGE = Pattern.compile("!\\[([^\\]]*)\\]\\([^)]*\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\([^)]*\\)");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern LINE_PREFIX = Pattern.compile(
            "(?m)^\\s{0,3}(#{1,6}\\s+|>\\s*|[-*+]\\s+|\\d+\\.\\s+|\\|)");
    private static final Pattern MARKDOWN_MARKS = Pattern.compile("[*_~`]+");
    private static final Pattern TABLE_PIPE = Pattern.compile("\\|");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private ExcerptGenerator() {
    }

    public static String generate(String markdown, String fallbackTitle) {
        String text = markdown == null ? "" : markdown;
        text = FENCED_CODE.matcher(text).replaceAll(" ");
        text = FENCE_LINE.matcher(text).replaceAll(" ");
        text = IMAGE.matcher(text).replaceAll("$1");
        text = LINK.matcher(text).replaceAll("$1");
        text = HTML_TAG.matcher(text).replaceAll(" ");
        text = LINE_PREFIX.matcher(text).replaceAll("");
        text = MARKDOWN_MARKS.matcher(text).replaceAll("");
        text = TABLE_PIPE.matcher(text).replaceAll(" ");
        text = WHITESPACE.matcher(text).replaceAll(" ").strip();
        if (text.isEmpty() && fallbackTitle != null) {
            text = fallbackTitle.strip();
        }
        if (text.codePointCount(0, text.length()) > MAX_LENGTH) {
            int endIndex = text.offsetByCodePoints(0, MAX_LENGTH - 1);
            text = text.substring(0, endIndex) + "…";
        }
        return text;
    }
}
