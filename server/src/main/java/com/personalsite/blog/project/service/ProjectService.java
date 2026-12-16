package com.personalsite.blog.project.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.JsonFields;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.music.service.MomentTimes;
import com.personalsite.blog.project.domain.Project;
import com.personalsite.blog.project.dto.ProjectView;
import com.personalsite.blog.project.mapper.ProjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
public class ProjectService {

    public static final int MAX_TITLE = 150;
    public static final int MAX_DESCRIPTION = 5000;
    public static final int MAX_TECH = 30;
    public static final int MAX_TECH_ITEM = 40;
    public static final Set<String> STATUSES = Set.of("PLANNED", "ACTIVE", "COMPLETED", "ARCHIVED");
    private static final Set<String> ALLOWED = JsonFields.fields(
            "title", "cover", "description", "techStack", "repoUrl", "demoUrl", "status", "sortOrder", "published");
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final ProjectMapper projectMapper;
    private final MediaReferenceGuard mediaReferenceGuard;
    private final ObjectMapper objectMapper;

    public ProjectService(ProjectMapper projectMapper, MediaReferenceGuard mediaReferenceGuard,
                          ObjectMapper objectMapper) {
        this.projectMapper = projectMapper;
        this.mediaReferenceGuard = mediaReferenceGuard;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProjectView> listPublic(String pageRaw, String sizeRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = projectMapper.countPublished();
        List<ProjectView> items = total == 0 ? List.of()
                : projectMapper.selectPublishedPage(size, (long) (page - 1) * size).stream().map(this::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public ProjectView detailPublic(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Project project = projectMapper.selectPublishedById(id);
        if (project == null) {
            throw ApiException.resourceNotFound();
        }
        return toView(project);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProjectView> listAdmin(String pageRaw, String sizeRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = projectMapper.countAdmin();
        List<ProjectView> items = total == 0 ? List.of()
                : projectMapper.selectAdminPage(size, (long) (page - 1) * size).stream().map(this::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public ProjectView detailAdmin(String idRaw) {
        return toView(requireExisting(RequestParams.requiredId(idRaw)));
    }

    @Transactional
    public ProjectView create(JsonNode body) {
        ValidatedProject input = validate(body);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        LocalDateTime now = MomentTimes.nowUtc();
        Project project = new Project();
        apply(project, input);
        project.setCreatedAt(now);
        project.setUpdatedAt(now);
        projectMapper.insertProject(project);
        if (project.getId() == null) {
            throw new IllegalStateException("Project insert returned no id");
        }
        return toView(project);
    }

    @Transactional
    public ProjectView update(String idRaw, JsonNode body) {
        Long id = RequestParams.requiredId(idRaw);
        ValidatedProject input = validate(body);
        Project existing = requireExisting(id);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        apply(existing, input);
        existing.setUpdatedAt(MomentTimes.nowUtc());
        if (projectMapper.updateProject(existing) != 1) {
            throw ApiException.resourceNotFound();
        }
        return toView(existing);
    }

    @Transactional
    public void delete(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        requireExisting(id);
        if (projectMapper.deleteProjectById(id) != 1) {
            throw ApiException.resourceNotFound();
        }
    }

    private Project requireExisting(Long id) {
        Project project = projectMapper.selectProjectById(id);
        if (project == null) {
            throw ApiException.resourceNotFound();
        }
        return project;
    }

    private void apply(Project project, ValidatedProject input) {
        project.setTitle(input.title());
        project.setCover(input.cover());
        project.setDescription(input.description());
        project.setTechStack(writeJson(input.techStack()));
        project.setRepoUrl(input.repoUrl());
        project.setDemoUrl(input.demoUrl());
        project.setStatus(input.status());
        project.setSortOrder(input.sortOrder());
        project.setPublished(input.published());
    }

    record ValidatedProject(String title, String cover, String description, List<String> techStack,
                            String repoUrl, String demoUrl, String status, int sortOrder, boolean published,
                            Set<String> mediaKeys) {
    }

    static ValidatedProject validate(JsonNode body) {
        JsonFields.requireObject(body);
        for (String name : iterableNames(body)) {
            if (!ALLOWED.contains(name)) {
                throw ApiException.validation();
            }
        }
        String title = JsonFields.requireTrimmed(body, "title", MAX_TITLE);
        Set<String> mediaKeys = new java.util.LinkedHashSet<>();
        String cover = body.has("cover") ? JsonFields.optionalMedia(body, "cover", mediaKeys) : "";
        String description = body.has("description")
                ? JsonFields.optionalTrimmed(body, "description", MAX_DESCRIPTION) : "";
        List<String> techStack = body.has("techStack")
                ? JsonFields.shortTextList(body, "techStack", MAX_TECH, MAX_TECH_ITEM) : List.of();
        String repoUrl = body.has("repoUrl") ? JsonFields.optionalHttpsUrl(body, "repoUrl") : "";
        String demoUrl = body.has("demoUrl") ? JsonFields.optionalHttpsUrl(body, "demoUrl") : "";
        String status = JsonFields.requireText(body, "status");
        if (!STATUSES.contains(status)) {
            throw ApiException.validation();
        }
        JsonFields.SortPublish sp = JsonFields.sortAndPublish(body, 0, false);
        return new ValidatedProject(title, cover, description, techStack, repoUrl, demoUrl, status,
                sp.sortOrder(), sp.published(), Set.copyOf(mediaKeys));
    }

    private static Iterable<String> iterableNames(JsonNode body) {
        List<String> names = new java.util.ArrayList<>();
        body.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private ProjectView toView(Project p) {
        return new ProjectView(String.valueOf(p.getId()), p.getTitle(), p.getCover() == null ? "" : p.getCover(),
                p.getDescription() == null ? "" : p.getDescription(), readTech(p.getTechStack()),
                p.getRepoUrl() == null ? "" : p.getRepoUrl(), p.getDemoUrl() == null ? "" : p.getDemoUrl(),
                p.getStatus(), p.getSortOrder(), p.isPublished(), MomentTimes.toInstant(p.getCreatedAt()),
                MomentTimes.toInstant(p.getUpdatedAt()));
    }

    private List<String> readTech(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> parsed = objectMapper.readValue(json, STRING_LIST);
            return parsed == null ? List.of() : parsed;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to deserialize project techStack", ex);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize project techStack", ex);
        }
    }
}
