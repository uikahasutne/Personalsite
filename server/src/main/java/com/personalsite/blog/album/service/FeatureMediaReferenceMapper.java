package com.personalsite.blog.album.service;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * Reference lookup used by {@link FeatureMediaReferenceChecker}. Scalar columns hold at most one
 * local media URL and are compared exactly; the moment images JSON array is searched with
 * JSON_CONTAINS + JSON_QUOTE so only an exact array element matches.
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
            + "(SELECT COUNT(*) FROM moment WHERE JSON_CONTAINS(images, JSON_QUOTE(#{url}))) + "
            + "(SELECT COUNT(*) FROM profile WHERE id = 1 AND avatar = #{url})")
    long countReferences(@Param("url") String url);
}
