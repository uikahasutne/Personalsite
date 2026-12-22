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
    @org.apache.ibatis.annotations.Update("UPDATE media SET folder = #{folder} WHERE id = #{id}")
    int move(@Param("id") Long id, @Param("folder") String folder);


    @Insert("INSERT INTO media (storage_key, original_name, folder, mime_type, size_bytes, width, height, created_at) "
            + "VALUES (#{storageKey}, #{originalName}, #{folder}, #{mimeType}, #{sizeBytes}, #{width}, #{height}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertMedia(MediaAsset media);

    @Select("SELECT id, storage_key, original_name, folder, mime_type, size_bytes, width, height, created_at "
            + "FROM media WHERE id = #{id}")
    MediaAsset selectMediaById(@Param("id") Long id);

    /**
     * Locks the media row for the duration of the current transaction. Used by delete before
     * checking references so writers that add references (settings/articles) are serialized.
     */
    @Select("SELECT id, storage_key, original_name, folder, mime_type, size_bytes, width, height, created_at "
            + "FROM media WHERE id = #{id} FOR UPDATE")
    MediaAsset selectMediaByIdForUpdate(@Param("id") Long id);

    /**
     * Non-locking lookup of media ids by storage key. Reference writers use it to obtain the
     * primary keys and then lock those rows by primary key in ascending id order, so every
     * writer (including delete, which locks the primary row first) acquires primary locks in the
     * same order and never deadlocks with delete's later secondary-index maintenance.
     */
    @Select("<script>"
            + "SELECT id FROM media WHERE storage_key IN "
            + "<foreach collection='keys' item='key' open='(' separator=',' close=')'>#{key}</foreach>"
            + "</script>")
    List<Long> selectIdsByStorageKeys(@Param("keys") List<String> keys);

    /**
     * Locks the given media rows by primary key in ascending id order and returns the ids that
     * still exist (locking read sees the latest committed state).
     */
    @Select("<script>"
            + "SELECT id FROM media WHERE id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach> "
            + "ORDER BY id FOR UPDATE"
            + "</script>")
    List<Long> selectIdsByIdsForUpdate(@Param("ids") List<Long> ids);

    @Select("SELECT id, storage_key, original_name, folder, mime_type, size_bytes, width, height, created_at "
            + "FROM media WHERE storage_key = #{storageKey}")
    MediaAsset selectMediaByStorageKey(@Param("storageKey") String storageKey);

    /**
     * Locking read by storage key used by feature-module writers (album photos) that need the
     * media dimensions after acquiring the shared media row lock in ascending id order. Returns
     * null when the row is missing or was concurrently deleted.
     */
    @Select("SELECT id, storage_key, original_name, folder, mime_type, size_bytes, width, height, created_at "
            + "FROM media WHERE storage_key = #{storageKey} FOR UPDATE")
    MediaAsset selectMediaByStorageKeyForUpdate(@Param("storageKey") String storageKey);

    @Delete("DELETE FROM media WHERE id = #{id}")
    int deleteMediaById(@Param("id") Long id);

    @Select("<script>"
            + "SELECT id, storage_key, original_name, folder, mime_type, size_bytes, width, height, created_at "
            + "FROM media "
            + "<where>"
            + "<if test='qLike != null'>original_name LIKE CONCAT('%', #{qLike}, '%') ESCAPE '!'</if>"
            + "<if test='folder != null'> AND folder = #{folder}</if>"
            + "</where> "
            + "ORDER BY created_at DESC, id DESC "
            + "LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<MediaAsset> selectMediaPage(@Param("folder") String folder, @Param("qLike") String qLike,
                                     @Param("limit") int limit,
                                     @Param("offset") long offset);

    @Select("<script>"
            + "SELECT COUNT(*) FROM media "
            + "<where>"
            + "<if test='qLike != null'>original_name LIKE CONCAT('%', #{qLike}, '%') ESCAPE '!'</if>"
            + "<if test='folder != null'> AND folder = #{folder}</if>"
            + "</where>"
            + "</script>")
    long countMediaPage(@Param("folder") String folder, @Param("qLike") String qLike);
}
