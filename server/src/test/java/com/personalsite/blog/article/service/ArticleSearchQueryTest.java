package com.personalsite.blog.article.service;

import com.personalsite.blog.common.error.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArticleSearchQueryTest {

    @Test
    void blankQueriesAreInactive() {
        assertFalse(ArticleSearchQuery.of(null).isActive());
        assertFalse(ArticleSearchQuery.of("").isActive());
        assertFalse(ArticleSearchQuery.of("   \t ").isActive());
    }

    @Test
    void trimsAndLimitsToOneHundredCodePoints() {
        ArticleSearchQuery query = ArticleSearchQuery.of("  中文搜索  ");
        assertTrue(query.isActive());
        assertTrue(query.isUseFulltext());
        assertEquals("中文搜索", query.getText());
        assertEquals("中文搜索", query.getLikePattern());

        String exactlyHundred = "字".repeat(100);
        assertEquals(exactlyHundred, ArticleSearchQuery.of(exactlyHundred).getText());

        ApiException tooLong = assertThrows(ApiException.class,
                () -> ArticleSearchQuery.of("字".repeat(101)));
        assertEquals("VALIDATION_ERROR", tooLong.getCode());
        assertEquals(400, tooLong.getStatus().value());
    }

    @Test
    void singleCharacterDisablesFulltextBecauseNgramTokenSizeIsTwo() {
        ArticleSearchQuery single = ArticleSearchQuery.of("龙");
        assertTrue(single.isActive());
        assertFalse(single.isUseFulltext());
        assertEquals("龙", single.getLikePattern());
    }

    @Test
    void escapesLikeWildcardsAndDisablesNgramWhenWildcardsAppear() {
        ArticleSearchQuery percent = ArticleSearchQuery.of("100%");
        assertFalse(percent.isUseFulltext(), "wildcard query must not be widened by ngram tokens");
        assertEquals("100!%", percent.getLikePattern());

        ArticleSearchQuery underscore = ArticleSearchQuery.of("a_b");
        assertFalse(underscore.isUseFulltext());
        assertEquals("a!_b", underscore.getLikePattern());

        ArticleSearchQuery both = ArticleSearchQuery.of("a!%_b");
        assertFalse(both.isUseFulltext());
        assertEquals("a!!!%!_b", both.getLikePattern(), "escape char itself, percent and underscore");

        ArticleSearchQuery symbols = ArticleSearchQuery.of("C++");
        assertTrue(symbols.isUseFulltext(), "ngram may cover some symbol strings; literal LIKE supplements");
        assertEquals("C++", symbols.getLikePattern());
    }
}
