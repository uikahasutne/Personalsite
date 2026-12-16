package com.personalsite.blog.media.mapper;

import com.personalsite.blog.media.domain.MediaAsset;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MediaMapper {

    @Insert("INSERT INTO media (storage_key, original_name, mime_type, size_bytes, width, height, created_at) "
            + "VALUES (#{storageKey}, #{originalName}, #{mimeType}, #{sizeBytes}, #{width}, #{height}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertMedia(MediaAsset media);

    @Select("SELECT id, storage_key, original_name, mime_type, size_bytes, width, height, created_at "
            + "FROM media WHERE id = #{id}")
    MediaAsset selectMediaById(@Param("id") Long id);

    @Select("SELECT id, storage_key, original_name, mime_type, size_bytes, width, height, created_at "
            + "FROM media WHERE storage_key = #{storageKey}")
    MediaAsset selectMediaByStorageKey(@Param("storageKey") String storageKey);

    @Delete("DELETE FROM media WHERE id = #{id}")
    int deleteMediaById(@Param("id") Long id);

    @Select("<script>"
            + "SELECT id, storage_key, original_name, mime_type, size_bytes, width, height, created_at "
            + "FROM media "
            + "<where>"
            + "<if test='qLike != null'>original_name LIKE CONCAT('%', #{qLike}, '%') ESCAPE '!'</if>"
            + "</where> "
            + "ORDER BY created_at DESC, id DESC "
            + "LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<MediaAsset> selectMediaPage(@Param("qLike") String qLike,
                                     @Param("limit") int limit,
                                     @Param("offset") long offset);

    @Select("<script>"
            + "SELECT COUNT(*) FROM media "
            + "<where>"
            + "<if test='qLike != null'>original_name LIKE CONCAT('%', #{qLike}, '%') ESCAPE '!'</if>"
            + "</where>"
            + "</script>")
    long countMediaPage(@Param("qLike") String qLike);
}
