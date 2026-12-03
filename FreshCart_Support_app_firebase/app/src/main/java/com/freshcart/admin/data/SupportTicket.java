package com.freshcart.admin.data;

import com.google.firebase.Timestamp;

public class SupportTicket {
    private String id;
    private String title;
    private String description;
    private String priority; // Low, Normal, Urgent
    private String status; // open, pending, resolved
    private String createdBy;
    private String guestName;
    private Timestamp createdAt;
    // Fields matching Main App's SupportTicket Kotlin model
    private String orderId;
    private String issueType;
    private String userId;
    private String userName;
    private String userEmail;
    private String imageUrl;
    private String refundId;
    private long refundedAt;
    private long timestamp;

    public SupportTicket() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public String getGuestName() { return guestName; }
    public void setGuestName(String guestName) { this.guestName = guestName; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
    // New fields
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getIssueType() { return issueType != null ? issueType : (title != null ? title : "Support Ticket"); }
    public void setIssueType(String issueType) { this.issueType = issueType; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public String getRefundId() { return refundId; }
    public void setRefundId(String refundId) { this.refundId = refundId; }
    public long getRefundedAt() { return refundedAt; }
    public void setRefundedAt(long refundedAt) { this.refundedAt = refundedAt; }
    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
}
