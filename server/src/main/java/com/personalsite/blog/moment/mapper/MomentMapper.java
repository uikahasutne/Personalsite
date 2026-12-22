package com.personalsite.blog.moment.mapper;

import com.personalsite.blog.moment.domain.Moment;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface MomentMapper {

    String COLUMNS = "id, text, channel, images, sort_order, published, published_at, created_at, updated_at";

    @Insert("INSERT INTO moment (text, channel, images, sort_order, published, published_at, created_at, updated_at) "
            + "VALUES (#{text}, #{channel}, #{images}, #{sortOrder}, #{published}, #{publishedAt}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertMoment(Moment moment);

    @Update("UPDATE moment SET text = #{text}, channel = #{channel}, images = #{images}, sort_order = #{sortOrder}, "
            + "published = #{published}, published_at = #{publishedAt}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateMoment(Moment moment);

    @Select("SELECT " + COLUMNS + " FROM moment WHERE id = #{id}")
    Moment selectMomentById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM moment WHERE id = #{id} AND published = TRUE")
    Moment selectPublishedById(@Param("id") Long id);

    @Delete("DELETE FROM moment WHERE id = #{id}")
    int deleteMomentById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM moment WHERE published = TRUE AND (#{channel} IS NULL OR channel = #{channel}) "
            + "ORDER BY published_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Moment> selectPublishedPage(@Param("channel") String channel, @Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM moment WHERE published = TRUE AND (#{channel} IS NULL OR channel = #{channel})")
    long countPublished(@Param("channel") String channel);

    @Select("SELECT " + COLUMNS + " FROM moment ORDER BY sort_order ASC, created_at DESC, id DESC "
            + "LIMIT #{limit} OFFSET #{offset}")
    List<Moment> selectAdminPage(@Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM moment")
    long countAdmin();
}
