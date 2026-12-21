package com.personalsite.blog.settings.mapper;

import com.personalsite.blog.settings.domain.SiteSettingEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface SiteSettingMapper {

    String COLUMNS = "id, revision, name, logo, avatar, signature, backgrounds, accent, font, "
            + "opacity, blur, motion, particles, navigation, modules, socials, footer, player, "
            + "seo, announcement, studio, updated_at";

    @Select("SELECT " + COLUMNS + " FROM site_setting WHERE id = 1")
    SiteSettingEntity selectSettings();

    /**
     * Locks the single settings row so concurrent saves compare and update the revision
     * serially. Reference media locks are acquired afterwards via MediaReferenceGuard.
     */
    @Select("SELECT " + COLUMNS + " FROM site_setting WHERE id = 1 FOR UPDATE")
    SiteSettingEntity selectSettingsForUpdate();

    @Update("UPDATE site_setting SET revision = #{setting.revision}, name = #{setting.name}, "
            + "logo = #{setting.logo}, avatar = #{setting.avatar}, signature = #{setting.signature}, "
            + "backgrounds = #{setting.backgrounds}, accent = #{setting.accent}, font = #{setting.font}, "
            + "opacity = #{setting.opacity}, blur = #{setting.blur}, motion = #{setting.motion}, "
            + "particles = #{setting.particles}, navigation = #{setting.navigation}, "
            + "modules = #{setting.modules}, socials = #{setting.socials}, footer = #{setting.footer}, "
            + "player = #{setting.player}, seo = #{setting.seo}, announcement = #{setting.announcement}, "
            + "studio = #{setting.studio}, updated_at = #{setting.updatedAt} "
            + "WHERE id = 1 AND revision = #{expectedRevision}")
    int updateSettings(@Param("setting") SiteSettingEntity setting,
                       @Param("expectedRevision") long expectedRevision);
}
