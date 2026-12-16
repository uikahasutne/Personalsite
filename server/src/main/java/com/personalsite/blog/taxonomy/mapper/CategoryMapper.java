package com.personalsite.blog.taxonomy.mapper;

import com.personalsite.blog.taxonomy.domain.Category;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface CategoryMapper {

    @Select("SELECT id, name, created_at, updated_at FROM category WHERE name = #{name}")
    Category findByName(@Param("name") String name);

    @Select("SELECT id, name, created_at, updated_at FROM category WHERE id = #{id}")
    Category findById(@Param("id") Long id);

    @Select("<script>"
            + "SELECT id, name, created_at, updated_at FROM category WHERE id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    List<Category> findByIds(@Param("ids") Collection<Long> ids);

    /**
     * Finds or creates the category by unique name inside the caller's transaction. Concurrent
     * creators converge on the same row because the unique key resolves the duplicate.
     */
    @Insert("INSERT INTO category (name, created_at, updated_at) VALUES (#{name}, #{createdAt}, #{updatedAt}) "
            + "ON DUPLICATE KEY UPDATE updated_at = updated_at")
    int upsertByName(@Param("name") String name,
                     @Param("createdAt") LocalDateTime createdAt,
                     @Param("updatedAt") LocalDateTime updatedAt);

    @Select("SELECT c.id AS id, c.name AS name, COUNT(*) AS article_count "
            + "FROM category c "
            + "JOIN article a ON a.category_id = c.id AND a.status = 'PUBLISHED' "
            + "GROUP BY c.id, c.name "
            + "ORDER BY c.name ASC, c.id ASC")
    List<CountedTermRow> selectCountedPublished();
}
