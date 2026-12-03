package com.example.freshcart.firebase;

import android.util.Log;

import com.example.freshcart.models.CarouselItem;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

public class CarouselRepository {
    private static final String COLLECTION_CAROUSELS = "carousels";

    public interface OnCarouselItemsLoaded {
        void onLoaded(List<CarouselItem> items);
    }

    public static void fetchCarouselItems(OnCarouselItemsLoaded callback) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection(COLLECTION_CAROUSELS).get().addOnCompleteListener(task -> {
            List<CarouselItem> items = new ArrayList<>();
            if (task.isSuccessful() && task.getResult() != null) {
                for (QueryDocumentSnapshot document : task.getResult()) {
                    CarouselItem item = new CarouselItem();
                    item.setId(document.getId());
                    item.setImageUrl(document.getString("imageUrl") != null ? document.getString("imageUrl") : "");
                    item.setTitle(document.getString("title") != null ? document.getString("title") : "");
                    item.setCategory(document.getString("category") != null ? document.getString("category") : "");
                    items.add(item);
                }
            } else {
                Log.e("CarouselRepository", "Error getting carousel items", task.getException());
            }
            // Add a default item if empty
            if (items.isEmpty()) {
                CarouselItem defaultItem = new CarouselItem();
                defaultItem.setId("default_1");
                defaultItem.setImageUrl("https://firebasestorage.googleapis.com/v0/b/freshcart-grocery.appspot.com/o/banners%2Fbanner_offer.png?alt=media"); // Placeholder
                defaultItem.setTitle("Fresh Vegetables");
                defaultItem.setCategory("All");
                items.add(defaultItem);
            }
            if (callback != null) {
                callback.onLoaded(items);
            }
        });
    }

    public static void saveCarouselItem(CarouselItem item, Runnable onSuccess, Runnable onFailure) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        String id = item.getId().isEmpty() ? db.collection(COLLECTION_CAROUSELS).document().getId() : item.getId();
        item.setId(id);

        db.collection(COLLECTION_CAROUSELS).document(id).set(item)
                .addOnSuccessListener(aVoid -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.run(); });
    }

    public static void deleteCarouselItem(String id, Runnable onSuccess, Runnable onFailure) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection(COLLECTION_CAROUSELS).document(id).delete()
                .addOnSuccessListener(aVoid -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.run(); });
    }
}
