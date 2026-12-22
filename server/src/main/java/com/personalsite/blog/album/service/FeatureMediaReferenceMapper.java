package com.personalsite.blog.album.service;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * Reference lookup used by {@link FeatureMediaReferenceChecker}. Scalar columns hold at most one
 * local media URL and are compared exactly; the moment images JSON array is searched with
 * JSON_CONTAINS + JSON_QUOTE so only an exact array element matches. The Markdown profile intro
 * is read separately and parsed with MediaUrls.
 */
@Mapper
public interface FeatureMediaReferenceMapper {

    @Select("SELECT "
            + "(SELECT COUNT(*) FROM music WHERE cover = #{url}) + "
            + "(SELECT COUNT(*) FROM game WHERE cover = #{url}) + "
            + "(SELECT COUNT(*) FROM album WHERE cover = #{url}) + "
            + "(SELECT COUNT(*) FROM album_photo WHERE image = #{url}) + "
            + "(SELECT COUNT(*) FROM project WHERE cover = #{url}) + "
            + "(SELECT COUNT(*) FROM project WHERE JSON_CONTAINS(tech_stack, JSON_QUOTE(#{url}))) + "
            + "(SELECT COUNT(*) FROM moment WHERE JSON_CONTAINS(images, JSON_QUOTE(#{url})) OR INSTR(text, #{url}) > 0) + "
            + "(SELECT COUNT(*) FROM profile WHERE id = 1 AND (avatar = #{url} OR photo = #{url}))")
    long countReferences(@Param("url") String url);

    /**
     * Reads the Markdown intro so the checker can extract exact local media keys with
     * {@code MediaUrls.extractKeys}; plain read, non-locking, participates in the delete
     * transaction snapshot.
     */
    @Select("SELECT intro FROM profile WHERE id = 1")
    String selectProfileIntro();
}
