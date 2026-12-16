package com.personalsite.blog.taxonomy.mapper;

import com.personalsite.blog.taxonomy.domain.Tag;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface TagMapper {

    @Select("SELECT id, name, created_at, updated_at FROM tag WHERE name = #{name}")
    Tag findByName(@Param("name") String name);

    @Insert("INSERT INTO tag (name, created_at, updated_at) VALUES (#{name}, #{createdAt}, #{updatedAt}) "
            + "ON DUPLICATE KEY UPDATE updated_at = updated_at")
    int upsertByName(@Param("name") String name,
                     @Param("createdAt") LocalDateTime createdAt,
                     @Param("updatedAt") LocalDateTime updatedAt);

    @Select("SELECT t.id AS id, t.name AS name, COUNT(*) AS article_count "
            + "FROM tag t "
            + "JOIN article_tag at ON at.tag_id = t.id "
            + "JOIN article a ON a.id = at.article_id AND a.status = 'PUBLISHED' "
            + "GROUP BY t.id, t.name "
            + "ORDER BY t.name ASC, t.id ASC")
    List<CountedTermRow> selectCountedPublished();

    @Select("<script>"
            + "SELECT at.article_id AS article_id, t.id AS tag_id, t.name AS tag_name "
            + "FROM article_tag at JOIN tag t ON t.id = at.tag_id "
            + "WHERE at.article_id IN "
            + "<foreach collection='articleIds' item='articleId' open='(' separator=',' close=')'>#{articleId}</foreach>"
            + " ORDER BY t.name ASC, t.id ASC"
            + "</script>")
    List<TagAssignmentRow> selectTagRowsByArticleIds(@Param("articleIds") Collection<Long> articleIds);
}
