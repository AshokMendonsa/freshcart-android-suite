package com.freshcart.admin.models;

import com.google.firebase.firestore.ServerTimestamp;
import java.util.Date;

/**
 * Represents a single changelog entry stored in Firestore under
 * the collection: app_changelogs/{documentId}
 */
public class ChangelogEntry {

    private String id;
    private String version;       // e.g. "v2.3.1"
    private String title;         // e.g. "July Update"
    private String description;   // Full changelog text (supports \n for newlines)
    private String type;          // "feature", "bugfix", "improvement", "security"
    private boolean active;       // if false, won't be shown to users
    @ServerTimestamp
    private Date createdAt;
    private Date updatedAt;

    public ChangelogEntry() {} // Firestore requires empty constructor

    public ChangelogEntry(String version, String title, String description, String type) {
        this.version = version;
        this.title = title;
        this.description = description;
        this.type = type;
        this.active = true;
    }

    // Getters & Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }

    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
}
