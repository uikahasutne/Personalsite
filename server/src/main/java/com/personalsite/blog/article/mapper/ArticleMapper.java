package com.personalsite.blog.article.mapper;

import com.personalsite.blog.article.domain.Article;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface ArticleMapper {

    @Insert("INSERT INTO article (slug, title, excerpt, markdown, status, content_type, cover_url, category_id, published_at, "
            + "view_count, created_at, updated_at) "
            + "VALUES (#{slug}, #{title}, #{excerpt}, #{markdown}, #{status}, #{contentType}, #{coverUrl}, #{categoryId}, #{publishedAt}, "
            + "#{viewCount}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertArticle(Article article);

    @Update("UPDATE article SET slug = #{slug}, title = #{title}, excerpt = #{excerpt}, "
            + "markdown = #{markdown}, status = #{status}, content_type = #{contentType}, cover_url = #{coverUrl}, category_id = #{categoryId}, "
            + "published_at = #{publishedAt}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateArticle(Article article);

    @Select("SELECT id, slug, title, excerpt, markdown, status, content_type, cover_url, category_id, published_at, "
            + "view_count, created_at, updated_at FROM article WHERE id = #{id}")
    Article selectArticleById(@Param("id") Long id);

    /**
     * Locking read used by admin delete: the row lock serializes delete against concurrent
     * status updates/publishes, so a PUBLISHED article can never be deleted.
     */
    @Select("SELECT id, slug, title, excerpt, markdown, status, content_type, cover_url, category_id, published_at, "
            + "view_count, created_at, updated_at FROM article WHERE id = #{id} FOR UPDATE")
    Article selectArticleByIdForUpdate(@Param("id") Long id);

    /**
     * Conditional delete restricted to DRAFT rows. A concurrent publish either commits first (the
     * condition no longer matches, 0 rows deleted) or waits for the delete to commit and then
     * fails/updates 0 rows because the row is gone. article_tag rows are removed first by the
     * service (explicitly, not relying on a cascade).
     */
    @Delete("DELETE FROM article WHERE id = #{id} AND status = 'DRAFT'")
    int deleteDraftArticleById(@Param("id") Long id);

    @Select("SELECT id, slug, title, excerpt, markdown, status, content_type, cover_url, category_id, published_at, "
            + "view_count, created_at, updated_at FROM article "
            + "WHERE slug = #{slug} AND status = 'PUBLISHED'")
    Article selectPublishedBySlug(@Param("slug") String slug);

    @Select("SELECT id, slug, title, excerpt, markdown, status, content_type, cover_url, category_id, published_at, "
            + "view_count, created_at, updated_at FROM article WHERE slug = #{slug}")
    Article selectBySlug(@Param("slug") String slug);

    @Update("UPDATE article SET view_count = view_count + 1 "
            + "WHERE slug = #{slug} AND status = 'PUBLISHED'")
    int incrementPublishedViewCount(@Param("slug") String slug);

    @Select("SELECT view_count FROM article WHERE slug = #{slug} AND status = 'PUBLISHED'")
    Long selectPublishedViewCount(@Param("slug") String slug);

    /**
     * Counts all articles (drafts and published) whose content embeds the given literal media
     * URL pattern. Used by the media delete reference guard.
     */
    @Select("SELECT (SELECT COUNT(*) FROM category WHERE cover_url LIKE #{pattern}) + COUNT(*) FROM article WHERE title LIKE #{pattern} OR excerpt LIKE #{pattern} "
            + "OR markdown LIKE #{pattern} OR cover_url LIKE #{pattern}")
    long countByMediaUrl(@Param("pattern") String pattern);

    // ---- statements implemented in resources/mapper/ArticleMapper.xml ----

    List<Article> selectPublishedPage(@Param("searchActive") boolean searchActive,
                                      @Param("useFulltext") boolean useFulltext,
                                      @Param("q") String q,
                                      @Param("qLike") String qLike,
                                      @Param("categoryId") Long categoryId,
                                      @Param("tagId") Long tagId,
                                      @Param("publishedFrom") LocalDateTime publishedFrom,
                                      @Param("publishedTo") LocalDateTime publishedTo,
                                      @Param("limit") int limit,
                                      @Param("offset") long offset);

    long countPublishedPage(@Param("searchActive") boolean searchActive,
                            @Param("useFulltext") boolean useFulltext,
                            @Param("q") String q,
                            @Param("qLike") String qLike,
                            @Param("categoryId") Long categoryId,
                            @Param("tagId") Long tagId,
                            @Param("publishedFrom") LocalDateTime publishedFrom,
                            @Param("publishedTo") LocalDateTime publishedTo);

    List<Article> selectAdminPage(@Param("searchActive") boolean searchActive,
                                  @Param("useFulltext") boolean useFulltext,
                                  @Param("q") String q,
                                  @Param("qLike") String qLike,
                                  @Param("contentType") String contentType, @Param("status") String status,
                                  @Param("limit") int limit,
                                  @Param("offset") long offset);

    long countAdminPage(@Param("searchActive") boolean searchActive,
                        @Param("useFulltext") boolean useFulltext,
                        @Param("q") String q,
                        @Param("qLike") String qLike,
                        @Param("contentType") String contentType, @Param("status") String status);

    Article selectOlderPublished(@Param("publishedAt") LocalDateTime publishedAt, @Param("id") Long id);

    Article selectNewerPublished(@Param("publishedAt") LocalDateTime publishedAt, @Param("id") Long id);

    List<Article> selectRelatedByTags(@Param("articleId") Long articleId, @Param("limit") int limit);

    List<Article> selectRelatedByCategory(@Param("categoryId") Long categoryId,
                                          @Param("excludeIds") Collection<Long> excludeIds,
                                          @Param("limit") int limit);

    List<ArchiveRow> selectArchives();
}
