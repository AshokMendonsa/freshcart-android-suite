package com.freshcart.admin.data;

/**
 * Model class representing a Sales Report in FreshCart.
 * Maps directly to Firestore documents under the "salesReports" collection.
 */
public class SalesReport {
    private String reportId;
    private String reportDate; // date representation or formatted timestamp
    private double totalRevenue;
    private int totalOrdersProcessed;
    private String topSellingCategory;

    // Required by Firestore for deserialization
    public SalesReport() {}

    public SalesReport(String reportId, String reportDate, double totalRevenue, int totalOrdersProcessed, String topSellingCategory) {
        this.reportId = reportId;
        this.reportDate = reportDate;
        this.totalRevenue = totalRevenue;
        this.totalOrdersProcessed = totalOrdersProcessed;
        this.topSellingCategory = topSellingCategory;
    }

    public String getReportId() {
        return reportId;
    }

    public void setReportId(String reportId) {
        this.reportId = reportId;
    }

    public String getReportDate() {
        return reportDate;
    }

    public void setReportDate(String reportDate) {
        this.reportDate = reportDate;
    }

    public double getTotalRevenue() {
        return totalRevenue;
    }

    public void setTotalRevenue(double totalRevenue) {
        this.totalRevenue = totalRevenue;
    }

    public int getTotalOrdersProcessed() {
        return totalOrdersProcessed;
    }

    public void setTotalOrdersProcessed(int totalOrdersProcessed) {
        this.totalOrdersProcessed = totalOrdersProcessed;
    }

    public String getTopSellingCategory() {
        return topSellingCategory;
    }

    public void setTopSellingCategory(String topSellingCategory) {
        this.topSellingCategory = topSellingCategory;
    }
}
