package com.personalsite.blog.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.personalsite.blog.auth.domain.AdminUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface AdminUserMapper extends BaseMapper<AdminUser> {

    @Select("SELECT id, username, password_hash, enabled, token_version, created_at, updated_at "
            + "FROM admin_user WHERE username = #{username}")
    AdminUser findByUsername(@Param("username") String username);

    @Select("SELECT COUNT(*) FROM admin_user")
    long countAll();

    @Update("UPDATE admin_user SET token_version = token_version + 1, updated_at = #{updatedAt} "
            + "WHERE id = #{id} AND token_version = #{version}")
    int incrementTokenVersion(@Param("id") Long id, @Param("version") int version,
                              @Param("updatedAt") LocalDateTime updatedAt);
}
