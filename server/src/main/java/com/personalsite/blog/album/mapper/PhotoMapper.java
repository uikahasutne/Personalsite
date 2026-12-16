package com.personalsite.blog.album.mapper;

import com.personalsite.blog.album.domain.Photo;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface PhotoMapper {

    String COLUMNS = "p.id, p.album_id, p.image, p.caption, p.width, p.height, p.sort_order, p.published, "
            + "p.created_at, p.updated_at";

    @Insert("INSERT INTO album_photo (album_id, image, caption, width, height, sort_order, published, "
            + "created_at, updated_at) VALUES (#{albumId}, #{image}, #{caption}, #{width}, #{height}, "
            + "#{sortOrder}, #{published}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertPhoto(Photo photo);

    @Update("UPDATE album_photo SET album_id = #{albumId}, image = #{image}, caption = #{caption}, "
            + "width = #{width}, height = #{height}, sort_order = #{sortOrder}, published = #{published}, "
            + "updated_at = #{updatedAt} WHERE id = #{id}")
    int updatePhoto(Photo photo);

    @Select("SELECT " + COLUMNS + " FROM album_photo p WHERE p.id = #{id}")
    Photo selectPhotoById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM album_photo p JOIN album a ON a.id = p.album_id "
            + "WHERE p.id = #{id} AND p.published = TRUE AND a.published = TRUE")
    Photo selectPublishedPhotoById(@Param("id") Long id);

    @Delete("DELETE FROM album_photo WHERE id = #{id}")
    int deletePhotoById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM album_photo WHERE album_id = #{albumId}")
    long countByAlbumId(@Param("albumId") Long albumId);

    @Select("<script>"
            + "SELECT " + COLUMNS + " FROM album_photo p JOIN album a ON a.id = p.album_id "
            + "WHERE p.published = TRUE AND a.published = TRUE "
            + "<if test='albumId != null'>AND p.album_id = #{albumId} </if>"
            + "ORDER BY p.sort_order ASC, p.created_at DESC, p.id DESC LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<Photo> selectPublishedPage(@Param("albumId") Long albumId, @Param("limit") int limit,
                                    @Param("offset") long offset);

    @Select("<script>"
            + "SELECT COUNT(*) FROM album_photo p JOIN album a ON a.id = p.album_id "
            + "WHERE p.published = TRUE AND a.published = TRUE "
            + "<if test='albumId != null'>AND p.album_id = #{albumId} </if>"
            + "</script>")
    long countPublished(@Param("albumId") Long albumId);

    @Select("<script>"
            + "SELECT " + COLUMNS + " FROM album_photo p "
            + "<if test='albumId != null'>WHERE p.album_id = #{albumId} </if>"
            + "ORDER BY p.sort_order ASC, p.created_at DESC, p.id DESC LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<Photo> selectAdminPage(@Param("albumId") Long albumId, @Param("limit") int limit,
                                @Param("offset") long offset);

    @Select("<script>"
            + "SELECT COUNT(*) FROM album_photo p "
            + "<if test='albumId != null'>WHERE p.album_id = #{albumId} </if>"
            + "</script>")
    long countAdmin(@Param("albumId") Long albumId);
}
