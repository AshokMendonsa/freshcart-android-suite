package com.freshcart.admin.features.analytics;

import java.util.ArrayList;
import java.util.List;

public class AnalyticsData {
    private final List<Float> values;
    private final List<String> labels;
    private final String graphTitle;
    private final String metricSuffix;

    public AnalyticsData(List<Float> values, List<String> labels, String graphTitle, String metricSuffix) {
        this.values = values != null ? values : new ArrayList<>();
        this.labels = labels != null ? labels : new ArrayList<>();
        this.graphTitle = graphTitle;
        this.metricSuffix = metricSuffix;
    }

    public List<Float> getValues() {
        return values;
    }

    public List<String> getLabels() {
        return labels;
    }

    public String getGraphTitle() {
        return graphTitle;
    }

    public String getMetricSuffix() {
        return metricSuffix;
    }
}
