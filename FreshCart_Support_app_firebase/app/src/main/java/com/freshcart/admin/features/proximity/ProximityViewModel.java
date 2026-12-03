package com.freshcart.admin.features.proximity;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

public class ProximityViewModel extends ViewModel {

    private final ProximityService proximityService = new ProximityService();

    private final MutableLiveData<String> suggestionText = new MutableLiveData<>("");
    private final MutableLiveData<Boolean> isActionable = new MutableLiveData<>(false);
    private final MutableLiveData<String> targetOrderId = new MutableLiveData<>("");

    public LiveData<String> getSuggestionText() {
        return suggestionText;
    }

    public LiveData<Boolean> getIsActionable() {
        return isActionable;
    }

    public LiveData<String> getTargetOrderId() {
        return targetOrderId;
    }

    public void startProximityTracking() {
        proximityService.startTracking(new MatcherCallback() {
            @Override
            public void onMatchSuggested(String text, boolean actionable, String orderId) {
                suggestionText.postValue(text);
                isActionable.postValue(actionable);
                targetOrderId.postValue(orderId != null ? orderId : "");
            }

            @Override
            public void onReset() {
                suggestionText.postValue("");
                isActionable.postValue(false);
                targetOrderId.postValue("");
            }
        });
    }

    public void stopProximityTracking() {
        proximityService.stopTracking();
    }

    public void forceEarlyArrivalSimulation() {
        proximityService.setSimulatedTimes(18, 3); // 15 mins gap
    }

    public void forceOnTimeSimulation() {
        proximityService.setSimulatedTimes(5, 4); // 1 min gap
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        proximityService.stopTracking();
    }
}
