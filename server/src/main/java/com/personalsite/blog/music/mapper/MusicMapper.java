package com.personalsite.blog.music.mapper;

import com.personalsite.blog.music.domain.Music;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface MusicMapper {

    String COLUMNS = "id, title, artist, album, cover, audio_url, external_url, sort_order, published, created_at, updated_at";

    @Insert("INSERT INTO music (title, artist, album, cover, audio_url, external_url, sort_order, published, created_at, updated_at) "
            + "VALUES (#{title}, #{artist}, #{album}, #{cover}, #{audioUrl}, #{externalUrl}, #{sortOrder}, #{published}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertMusic(Music music);

    @Update("UPDATE music SET title = #{title}, artist = #{artist}, album = #{album}, cover = #{cover}, "
            + "audio_url = #{audioUrl}, external_url = #{externalUrl}, sort_order = #{sortOrder}, published = #{published}, "
            + "updated_at = #{updatedAt} WHERE id = #{id}")
    int updateMusic(Music music);

    @Select("SELECT " + COLUMNS + " FROM music WHERE id = #{id}")
    Music selectMusicById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM music WHERE id = #{id} AND published = TRUE")
    Music selectPublishedById(@Param("id") Long id);

    @Delete("DELETE FROM music WHERE id = #{id}")
    int deleteMusicById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM music WHERE published = TRUE "
            + "ORDER BY sort_order ASC, created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Music> selectPublishedPage(@Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM music WHERE published = TRUE")
    long countPublished();

    @Select("SELECT " + COLUMNS + " FROM music ORDER BY sort_order ASC, created_at DESC, id DESC "
            + "LIMIT #{limit} OFFSET #{offset}")
    List<Music> selectAdminPage(@Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM music")
    long countAdmin();
}
