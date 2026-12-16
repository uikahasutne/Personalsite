package com.personalsite.blog.album.mapper;

import com.personalsite.blog.album.domain.Album;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface AlbumMapper {

    String COLUMNS = "id, title, description, cover, sort_order, published, created_at, updated_at";

    @Insert("INSERT INTO album (title, description, cover, sort_order, published, created_at, updated_at) "
            + "VALUES (#{title}, #{description}, #{cover}, #{sortOrder}, #{published}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertAlbum(Album album);

    @Update("UPDATE album SET title = #{title}, description = #{description}, cover = #{cover}, "
            + "sort_order = #{sortOrder}, published = #{published}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateAlbum(Album album);

    @Select("SELECT " + COLUMNS + " FROM album WHERE id = #{id}")
    Album selectAlbumById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM album WHERE id = #{id} FOR UPDATE")
    Album selectAlbumByIdForUpdate(@Param("id") Long id);

    @Select("SELECT id, published FROM album WHERE id = #{id} FOR SHARE")
    Album lockAlbumForShare(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM album WHERE id = #{id} AND published = TRUE")
    Album selectPublishedById(@Param("id") Long id);

    @Delete("DELETE FROM album WHERE id = #{id}")
    int deleteAlbumById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM album WHERE published = TRUE "
            + "ORDER BY sort_order ASC, created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Album> selectPublishedPage(@Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM album WHERE published = TRUE")
    long countPublished();

    @Select("SELECT " + COLUMNS + " FROM album ORDER BY sort_order ASC, created_at DESC, id DESC "
            + "LIMIT #{limit} OFFSET #{offset}")
    List<Album> selectAdminPage(@Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM album")
    long countAdmin();
}
