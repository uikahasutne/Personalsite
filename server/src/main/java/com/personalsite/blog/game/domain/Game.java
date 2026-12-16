package com.personalsite.blog.game.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Persistence row for a game collection entry. */
public class Game {
    private Long id;
    private String title;
    private String cover;
    private String description;
    private String playStatus;
    private BigDecimal rating;
    private BigDecimal hours;
    private String review;
    private String steamAppId;
    private int sortOrder;
    private boolean published;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCover() { return cover; }
    public void setCover(String cover) { this.cover = cover; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPlayStatus() { return playStatus; }
    public void setPlayStatus(String playStatus) { this.playStatus = playStatus; }
    public BigDecimal getRating() { return rating; }
    public void setRating(BigDecimal rating) { this.rating = rating; }
    public BigDecimal getHours() { return hours; }
    public void setHours(BigDecimal hours) { this.hours = hours; }
    public String getReview() { return review; }
    public void setReview(String review) { this.review = review; }
    public String getSteamAppId() { return steamAppId; }
    public void setSteamAppId(String steamAppId) { this.steamAppId = steamAppId; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public boolean isPublished() { return published; }
    public void setPublished(boolean published) { this.published = published; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
