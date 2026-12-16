package com.personalsite.blog.media.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Durable outbox for media object deletion. Rows are inserted in the same transaction that
 * deletes the media metadata and removed only after the stored object was deleted (or did not
 * exist), so failed post-commit cleanups remain recoverable.
 */
@Mapper
public interface MediaCleanupMapper {

    @Insert("INSERT INTO media_cleanup_task (storage_key, attempts, created_at, updated_at) "
            + "VALUES (#{storageKey}, 0, #{now}, #{now}) "
            + "ON DUPLICATE KEY UPDATE updated_at = updated_at")
    int insertTask(@Param("storageKey") String storageKey, @Param("now") LocalDateTime now);

    @Select("SELECT storage_key FROM media_cleanup_task ORDER BY id LIMIT #{limit}")
    List<String> selectPendingKeys(@Param("limit") int limit);

    @Delete("DELETE FROM media_cleanup_task WHERE storage_key = #{storageKey}")
    int deleteTask(@Param("storageKey") String storageKey);

    @Update("UPDATE media_cleanup_task SET attempts = attempts + 1, last_error = #{lastError}, "
            + "updated_at = #{now} WHERE storage_key = #{storageKey}")
    int recordFailure(@Param("storageKey") String storageKey,
                      @Param("lastError") String lastError,
                      @Param("now") LocalDateTime now);
}
