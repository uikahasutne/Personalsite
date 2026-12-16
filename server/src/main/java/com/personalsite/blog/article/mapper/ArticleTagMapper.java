package com.personalsite.blog.article.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ArticleTagMapper {

    @Delete("DELETE FROM article_tag WHERE article_id = #{articleId}")
    int deleteByArticleId(@Param("articleId") Long articleId);

    @Insert("<script>"
            + "INSERT INTO article_tag (article_id, tag_id) VALUES "
            + "<foreach collection='tagIds' item='tagId' separator=','>(#{articleId}, #{tagId})</foreach>"
            + "</script>")
    int insertBatch(@Param("articleId") Long articleId, @Param("tagIds") List<Long> tagIds);
}
