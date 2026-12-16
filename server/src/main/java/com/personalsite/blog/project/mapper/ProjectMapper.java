package com.personalsite.blog.project.mapper;

import com.personalsite.blog.project.domain.Project;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface ProjectMapper {

    String COLUMNS = "id, title, cover, description, tech_stack, repo_url, demo_url, status, sort_order, "
            + "published, created_at, updated_at";

    @Insert("INSERT INTO project (title, cover, description, tech_stack, repo_url, demo_url, status, sort_order, "
            + "published, created_at, updated_at) VALUES (#{title}, #{cover}, #{description}, #{techStack}, "
            + "#{repoUrl}, #{demoUrl}, #{status}, #{sortOrder}, #{published}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertProject(Project project);

    @Update("UPDATE project SET title = #{title}, cover = #{cover}, description = #{description}, "
            + "tech_stack = #{techStack}, repo_url = #{repoUrl}, demo_url = #{demoUrl}, status = #{status}, "
            + "sort_order = #{sortOrder}, published = #{published}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateProject(Project project);

    @Select("SELECT " + COLUMNS + " FROM project WHERE id = #{id}")
    Project selectProjectById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM project WHERE id = #{id} AND published = TRUE")
    Project selectPublishedById(@Param("id") Long id);

    @Delete("DELETE FROM project WHERE id = #{id}")
    int deleteProjectById(@Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM project WHERE published = TRUE "
            + "ORDER BY sort_order ASC, created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Project> selectPublishedPage(@Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM project WHERE published = TRUE")
    long countPublished();

    @Select("SELECT " + COLUMNS + " FROM project ORDER BY sort_order ASC, created_at DESC, id DESC "
            + "LIMIT #{limit} OFFSET #{offset}")
    List<Project> selectAdminPage(@Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM project")
    long countAdmin();
}
