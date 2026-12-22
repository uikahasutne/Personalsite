package com.personalsite.blog.profile.mapper;

import com.personalsite.blog.profile.domain.ProfileEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ProfileMapper {

    String COLUMNS = "id, intro, avatar, photo, socials, tech_stack, updated_at";

    @Select("SELECT " + COLUMNS + " FROM profile WHERE id = 1")
    ProfileEntity selectProfile();

    @Select("SELECT " + COLUMNS + " FROM profile WHERE id = 1 FOR UPDATE")
    ProfileEntity selectProfileForUpdate();

    @Update("UPDATE profile SET intro = #{profile.intro}, avatar = #{profile.avatar}, photo = #{profile.photo}, "
            + "socials = #{profile.socials}, tech_stack = #{profile.techStack}, updated_at = #{profile.updatedAt} "
            + "WHERE id = 1")
    int updateProfile(@Param("profile") ProfileEntity profile);
}
