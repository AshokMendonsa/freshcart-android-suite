package com.freshcart.admin.data;

import com.google.firebase.firestore.IgnoreExtraProperties;

@IgnoreExtraProperties
public class PushPromo {
    private String id;
    private String title;
    private String message;
    private String imageUrl;
    private long timestamp;
    private boolean active = true;

    public PushPromo() {
        this.active = true;
    }

    public PushPromo(String id, String title, String message, String imageUrl, long timestamp) {
        this.id = id;
        this.title = title;
        this.message = message;
        this.imageUrl = imageUrl;
        this.timestamp = timestamp;
        this.active = true;
    }

    public PushPromo(String id, String title, String message, String imageUrl, long timestamp, boolean active) {
        this.id = id;
        this.title = title;
        this.message = message;
        this.imageUrl = imageUrl;
        this.timestamp = timestamp;
        this.active = active;
    }

    public String getId() { return id != null ? id : ""; }
    public void setId(String id) { this.id = id; }

    public String getTitle() { return title != null ? title : ""; }
    public void setTitle(String title) { this.title = title; }

    public String getMessage() { return message != null ? message : ""; }
    public void setMessage(String message) { this.message = message; }

    public String getImageUrl() { return imageUrl != null ? imageUrl : ""; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
