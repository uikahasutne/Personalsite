package com.personalsite.blog.taxonomy.mapper;

import com.personalsite.blog.taxonomy.domain.Tag;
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
public interface TagMapper {

    @Select("SELECT id, name, created_at, updated_at FROM tag WHERE name = #{name}")
    Tag findByName(@Param("name") String name);

    @Select("SELECT id, name, created_at, updated_at FROM tag WHERE id = #{id}")
    Tag findById(@Param("id") Long id);

    @Select("SELECT id, name, created_at, updated_at FROM tag WHERE id = #{id} FOR UPDATE")
    Tag findByIdForUpdate(@Param("id") Long id);

    @Select("SELECT id, name, created_at, updated_at FROM tag WHERE name = #{name} FOR UPDATE")
    Tag findByNameForUpdate(@Param("name") String name);

    @Select("SELECT id FROM tag WHERE id = #{id} FOR SHARE")
    Long lockExistingForShare(@Param("id") Long id);

    @Insert("INSERT INTO tag (name, created_at, updated_at) VALUES (#{name}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertTag(Tag tag);

    @Update("UPDATE tag SET name = #{name}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateName(@Param("id") Long id, @Param("name") String name, @Param("updatedAt") LocalDateTime updatedAt);

    @Delete("DELETE FROM tag WHERE id = #{id}")
    int deleteTagById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM article_tag WHERE tag_id = #{id}")
    long countArticleReferences(@Param("id") Long id);


    @Select("SELECT t.id AS id, t.name AS name, COUNT(*) AS article_count "
            + "FROM tag t "
            + "JOIN article_tag at ON at.tag_id = t.id "
            + "JOIN article a ON a.id = at.article_id AND a.status = 'PUBLISHED' "
            + "GROUP BY t.id, t.name "
            + "ORDER BY t.name ASC, t.id ASC")
    List<CountedTermRow> selectCountedPublished();

    /**
     * Admin page including zero-reference tags, counting relations of drafts and published articles.
     */
    @Select("<script>"
            + "SELECT t.id AS id, t.name AS name, COUNT(at.article_id) AS article_count "
            + "FROM tag t "
            + "LEFT JOIN article_tag at ON at.tag_id = t.id "
            + "<where><if test='qLike != null'>t.name LIKE CONCAT('%', #{qLike}, '%') ESCAPE '!'</if></where> "
            + "GROUP BY t.id, t.name "
            + "ORDER BY t.name ASC, t.id ASC "
            + "LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<CountedTermRow> selectAdminPage(@Param("qLike") String qLike,
                                         @Param("limit") int limit,
                                         @Param("offset") long offset);

    @Select("<script>"
            + "SELECT COUNT(*) FROM tag t "
            + "<where><if test='qLike != null'>t.name LIKE CONCAT('%', #{qLike}, '%') ESCAPE '!'</if></where>"
            + "</script>")
    long countAdminPage(@Param("qLike") String qLike);

    @Select("<script>"
            + "SELECT at.article_id AS article_id, t.id AS tag_id, t.name AS tag_name "
            + "FROM article_tag at JOIN tag t ON t.id = at.tag_id "
            + "WHERE at.article_id IN "
            + "<foreach collection='articleIds' item='articleId' open='(' separator=',' close=')'>#{articleId}</foreach>"
            + " ORDER BY t.name ASC, t.id ASC"
            + "</script>")
    List<TagAssignmentRow> selectTagRowsByArticleIds(@Param("articleIds") Collection<Long> articleIds);
}
