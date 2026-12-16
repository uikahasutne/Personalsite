package com.personalsite.blog.game.mapper;

import com.personalsite.blog.game.domain.Game;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface GameMapper {

    String COLUMNS = "id, title, cover, description, play_status, rating, hours, review, steam_app_id, "
            + "sort_order, published, created_at, updated_at";

    @Insert("INSERT INTO game (title, cover, description, play_status, rating, hours, review, steam_app_id, "
            + "sort_order, published, created_at, updated_at) VALUES (#{title}, #{cover}, #{description}, "
            + "#{playStatus}, #{rating}, #{hours}, #{review}, #{steamAppId}, #{sortOrder}, #{published}, "
            + "#{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertGame(Game game);

    @Update("UPDATE game SET title = #{title}, cover = #{cover}, description = #{description}, "
            + "play_status = #{playStatus}, rating = #{rating}, hours = #{hours}, review = #{review}, "
            + "steam_app_id = #{steamAppId}, sort_order = #{sortOrder}, published = #{published}, "
            + "updated_at = #{updatedAt} WHERE id = #{id}")
    int updateGame(Game game);

    @Select("SELECT " + COLUMNS + " FROM game WHERE id = #{id}")
    Game selectGameById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM game WHERE id = #{id} AND published = TRUE")
    Game selectPublishedById(@Param("id") Long id);

    @Delete("DELETE FROM game WHERE id = #{id}")
    int deleteGameById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM game WHERE published = TRUE "
            + "ORDER BY sort_order ASC, created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Game> selectPublishedPage(@Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM game WHERE published = TRUE")
    long countPublished();

    @Select("SELECT " + COLUMNS + " FROM game ORDER BY sort_order ASC, created_at DESC, id DESC "
            + "LIMIT #{limit} OFFSET #{offset}")
    List<Game> selectAdminPage(@Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM game")
    long countAdmin();
}
