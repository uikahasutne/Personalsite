package com.personalsite.blog.taxonomy.mapper;

import com.personalsite.blog.taxonomy.domain.Category;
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
public interface CategoryMapper {
    @Update("UPDATE category SET cover_url = #{url}, updated_at = #{now} WHERE id = #{id}")
    void updateCover(@Param("id") Long id, @Param("url") String url, @Param("now") LocalDateTime now);


    @Select("SELECT id, name, content_type, cover_url, created_at, updated_at FROM category WHERE name = #{name} AND content_type = #{contentType}")
    Category findByName(@Param("name") String name, @Param("contentType") String contentType);

    @Select("SELECT id, name, content_type, cover_url, created_at, updated_at FROM category WHERE id = #{id}")
    Category findById(@Param("id") Long id);

    @Select("SELECT id, name, content_type, cover_url, created_at, updated_at FROM category WHERE id = #{id} FOR UPDATE")
    Category findByIdForUpdate(@Param("id") Long id);

    /**
     * Locking read used after an upsert so a concurrent creator's committed row is observed
     * (REPEATABLE READ plain reads would keep the older snapshot).
     */
    @Select("SELECT id, name, content_type, cover_url, created_at, updated_at FROM category WHERE name = #{name} AND content_type = #{contentType} FOR UPDATE")
    Category findByNameForUpdate(@Param("name") String name, @Param("contentType") String contentType);

    /**
     * Shared row lock by primary key (no gap lock) held until the article transaction commits.
     * Returns null when the row was concurrently deleted, so the caller can recreate it by name.
     */
    @Select("SELECT id FROM category WHERE id = #{id} FOR SHARE")
    Long lockExistingForShare(@Param("id") Long id);

    @Select("<script>"
            + "SELECT id, name, content_type, cover_url, created_at, updated_at FROM category WHERE id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    List<Category> findByIds(@Param("ids") Collection<Long> ids);

    /**
     * Admin create: plain insert so a duplicate name surfaces as a unique key violation
     * (409 TERM_CONFLICT) rather than silently reusing the existing row.
     */
    @Insert("INSERT INTO category (name, content_type, created_at, updated_at) VALUES (#{name}, #{contentType}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertCategory(Category category);

    @Update("UPDATE category SET name = #{name}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateName(@Param("id") Long id, @Param("name") String name, @Param("updatedAt") LocalDateTime updatedAt);

    @Delete("DELETE FROM category WHERE id = #{id}")
    int deleteCategoryById(@Param("id") Long id);

    /**
     * Counts every referencing article (draft and published) for the admin rename/delete result
     * and usage guard.
     */
    @Select("SELECT COUNT(*) FROM article WHERE category_id = #{id}")
    long countArticleReferences(@Param("id") Long id);


    @Select("SELECT c.id AS id, c.name AS name, c.cover_url, COUNT(*) AS article_count "
            + "FROM category c "
            + "JOIN article a ON a.category_id = c.id AND a.status = 'PUBLISHED' "
            + "GROUP BY c.id, c.name, c.cover_url "
            + "ORDER BY c.name ASC, c.id ASC")
    List<CountedTermRow> selectCountedPublished();

    /**
     * Admin page including zero-reference categories, counting drafts and published articles.
     */
    @Select("<script>"
            + "SELECT c.id AS id, c.name AS name, c.cover_url, COUNT(a.id) AS article_count "
            + "FROM category c "
            + "LEFT JOIN article a ON a.category_id = c.id "
            + "<where>c.content_type = #{contentType} <if test='qLike != null'>AND c.name LIKE CONCAT('%', #{qLike}, '%') ESCAPE '!'</if></where> "
            + "GROUP BY c.id, c.name, c.cover_url "
            + "ORDER BY c.name ASC, c.id ASC "
            + "LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<CountedTermRow> selectAdminPage(@Param("contentType") String contentType, @Param("qLike") String qLike,
                                         @Param("limit") int limit,
                                         @Param("offset") long offset);

    @Select("<script>"
            + "SELECT COUNT(*) FROM category c "
            + "<where>c.content_type = #{contentType} <if test='qLike != null'>AND c.name LIKE CONCAT('%', #{qLike}, '%') ESCAPE '!'</if></where>"
            + "</script>")
    long countAdminPage(@Param("contentType") String contentType, @Param("qLike") String qLike);
}
