package com.freshcart.admin.features.analytics;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.Arrays;

public class AnalyticsViewModel extends ViewModel {

    private final MutableLiveData<AnalyticsData> driverForecastData = new MutableLiveData<>();
    private final MutableLiveData<AnalyticsData> vendorFulfillmentData = new MutableLiveData<>();

    public AnalyticsViewModel() {
        loadMockAnalytics();
    }

    public LiveData<AnalyticsData> getDriverForecastData() {
        return driverForecastData;
    }

    public LiveData<AnalyticsData> getVendorFulfillmentData() {
        return vendorFulfillmentData;
    }

    private void loadMockAnalytics() {
        // Forecasted peak hours for drivers: 10AM (30%), 12PM (75%), 2PM (40%), 4PM (60%), 6PM (95%), 8PM (50%)
        AnalyticsData driverPeakHours = new AnalyticsData(
                Arrays.asList(30f, 75f, 40f, 60f, 95f, 50f),
                Arrays.asList("10 AM", "12 PM", "2 PM", "4 PM", "6 PM", "8 PM"),
                "Peak Hours & Heatmap Forecast",
                " orders/hr"
        );
        driverForecastData.setValue(driverPeakHours);

        // Fulfillment velocity for vendors: preparation times (min) over different periods
        AnalyticsData vendorSpeed = new AnalyticsData(
                Arrays.asList(12f, 18f, 22f, 15f, 25f, 10f),
                Arrays.asList("Mon", "Tue", "Wed", "Thu", "Fri", "Sat"),
                "Fulfillment Velocity (Prep Times)",
                " min"
        );
        vendorFulfillmentData.setValue(vendorSpeed);
    }
}
