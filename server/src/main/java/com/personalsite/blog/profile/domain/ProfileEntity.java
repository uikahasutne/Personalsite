package com.personalsite.blog.profile.domain;

import java.time.LocalDateTime;

/** Persistence row for the single profile record. Structured fields are stored as JSON strings. */
public class ProfileEntity {
    private Long id;
    private String intro;
    private String avatar;
    private String photo;
    public String getPhoto() { return photo; }
    public void setPhoto(String photo) { this.photo = photo; }
    private String socials;
    private String techStack;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getIntro() { return intro; }
    public void setIntro(String intro) { this.intro = intro; }
    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }
    public String getSocials() { return socials; }
    public void setSocials(String socials) { this.socials = socials; }
    public String getTechStack() { return techStack; }
    public void setTechStack(String techStack) { this.techStack = techStack; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
