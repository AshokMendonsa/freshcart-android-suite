package com.freshcart.admin.features.proximity;

public interface MatcherCallback {
    void onMatchSuggested(String suggestionText, boolean isActionable, String targetOrderId);
    void onReset();
}
