package com.freshcart.admin.ui.auth;

public class OnboardingItem {
    private String title;
    private String description;

    public OnboardingItem(String title, String description) {
        this.title = title;
        this.description = description;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }
}
