package com.example.freshcart.firebase;

import com.example.freshcart.models.Product;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.List;

/**
 * Java Repository for product catalog and real-time inventory synchronization in Firestore.
 * Listens directly to "products" and "inventory" collections in real-time so stock updates
 * performed by the Store Admin in the Support App immediately reflect in the Main App.
 */
public class ProductRepository {

    private static final String COLLECTION = "products";

    private ProductRepository() {}

    /**
     * Attaches a real-time Listener to fetch active products and react instantly to Admin stock/price updates.
     */
    public static ListenerRegistration listenToLiveProducts(ProductListCallback callback) {
        return FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) {
                        if (callback != null) callback.onResult(new ArrayList<>());
                        return;
                    }
                    List<Product> products = parseProducts(snapshot);
                    if (callback != null) callback.onResult(products);
                });
    }

    /**
     * Attaches a real-time Listener for a specific Category (e.g. Fruits, Vegetables, Dairy).
     */
    public static ListenerRegistration listenToProductsByCategory(String category, ProductListCallback callback) {
        return FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) {
                        if (callback != null) callback.onResult(new ArrayList<>());
                        return;
                    }
                    List<Product> all = parseProducts(snapshot);
                    List<Product> filtered = new ArrayList<>();
                    for (Product p : all) {
                        if (category == null || category.equalsIgnoreCase("All") ||
                                (p.getCategory() != null && p.getCategory().equalsIgnoreCase(category))) {
                            filtered.add(p);
                        }
                    }
                    if (callback != null) callback.onResult(filtered);
                });
    }

    /**
     * Attaches a real-time Listener for a single Product's stock availability (for Product Details Screen).
     */
    public static ListenerRegistration listenToProductDetails(String productId, SingleProductCallback callback) {
        if (productId == null || productId.trim().isEmpty()) {
            if (callback != null) callback.onResult(null);
            return null;
        }
        return FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(productId)
                .addSnapshotListener((doc, error) -> {
                    if (error == null && doc != null && doc.exists()) {
                        Product p = parseSingleProduct(doc);
                        if (callback != null) callback.onResult(p);
                        return;
                    }
                    // Fallback to query by "productId" field if document ID != productId
                    FirebaseFirestore.getInstance()
                            .collection(COLLECTION)
                            .whereEqualTo("productId", productId)
                            .limit(1)
                            .get()
                            .addOnSuccessListener(snapshot -> {
                                if (snapshot != null && !snapshot.isEmpty()) {
                                    Product p = parseSingleProduct(snapshot.getDocuments().get(0));
                                    if (callback != null) callback.onResult(p);
                                } else {
                                    if (callback != null) callback.onResult(null);
                                }
                            })
                            .addOnFailureListener(e -> {
                                if (callback != null) callback.onResult(null);
                            });
                });
    }

    /**
     * Fetches product recommendations based on Category (excluding current product).
     */
    public static void fetchRecommendations(String category, String excludeProductId, ProductListCallback callback) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<Product> list = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            if (!doc.getId().equals(excludeProductId)) {
                                Product p = parseSingleProduct(doc);
                                if (p != null && (category == null || category.equalsIgnoreCase("All") ||
                                        (p.getCategory() != null && p.getCategory().equalsIgnoreCase(category)))) {
                                    list.add(p);
                                    if (list.size() >= 6) break;
                                }
                            }
                        }
                    }
                    if (callback != null) callback.onResult(list);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onResult(new ArrayList<>());
                });
    }

    /** One-time fetch method for static queries */
    public static void fetchAllProducts(ProductListCallback callback) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot != null && !snapshot.isEmpty()) {
                        if (callback != null) callback.onResult(parseProducts(snapshot));
                    } else {
                        // Fallback check on inventory collection if products collection is empty
                        FirebaseFirestore.getInstance()
                                .collection("inventory")
                                .get()
                                .addOnSuccessListener(invSnap -> {
                                    if (callback != null) callback.onResult(parseProducts(invSnap));
                                })
                                .addOnFailureListener(e -> {
                                    if (callback != null) callback.onResult(new ArrayList<>());
                                });
                    }
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onResult(new ArrayList<>());
                });
    }

    private static List<Product> parseProducts(QuerySnapshot snapshot) {
        List<Product> list = new ArrayList<>();
        if (snapshot == null) return list;
        for (QueryDocumentSnapshot doc : snapshot) {
            Product p = parseSingleProduct(doc);
            if (p != null) {
                list.add(p);
            }
        }
        return list;
    }

    private static Product parseSingleProduct(DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) return null;
        try {
            Boolean isActive = doc.getBoolean("isActive");
            if (isActive == null) isActive = doc.getBoolean("inStock");
            if (isActive == null) isActive = true;

            Product p = doc.toObject(Product.class);
            if (p == null) {
                p = new Product();
            }

            p.setProductId(doc.getId());
            p.setId(doc.getId());

            // Handle name fallbacks
            if (p.getName() == null || p.getName().isEmpty()) {
                String altName = doc.getString("productName");
                if (altName == null || altName.isEmpty()) altName = doc.getString("name");
                if (altName != null) {
                    p.setName(altName);
                    p.setProductName(altName);
                }
            } else {
                p.setProductName(p.getName());
            }

            // Handle price fallbacks
            if (p.getPrice() <= 0) {
                Double altPrice = doc.getDouble("unitPrice");
                if (altPrice == null || altPrice <= 0) altPrice = doc.getDouble("price");
                if (altPrice != null && altPrice > 0) {
                    p.setPrice(altPrice);
                    p.setUnitPrice(altPrice);
                }
            } else {
                p.setUnitPrice(p.getPrice());
            }

            // Handle category
            if (p.getCategory() == null || p.getCategory().isEmpty()) {
                String altCat = doc.getString("category");
                if (altCat != null) p.setCategory(altCat);
            }

            // Handle image
            if (p.getCustomImageUrl() == null || p.getCustomImageUrl().isEmpty()) {
                String altImg = doc.getString("customImageUrl");
                if (altImg == null || altImg.isEmpty()) altImg = doc.getString("imageUrl");
                if (altImg == null || altImg.isEmpty()) altImg = doc.getString("imageName");
                if (altImg != null) {
                    p.setCustomImageUrl(altImg);
                    p.setImageName(altImg);
                }
            }

            // Handle unit
            if (p.getUnit() == null || p.getUnit().isEmpty()) {
                String altUnit = doc.getString("unit");
                if (altUnit != null) p.setUnit(altUnit);
                else p.setUnit("1 kg");
            }

            // Stock
            Long stock = doc.getLong("stockQuantity");
            if (stock == null) stock = doc.getLong("stock");
            if (stock != null) {
                p.setStockQuantity(stock.intValue());
            }

            p.setIsActive(isActive != null ? isActive : true);
            p.setInStock(p.getStockQuantity() > 0 && p.isActive());

            return p;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public interface ProductListCallback {
        void onResult(List<Product> products);
    }

    public interface SingleProductCallback {
        void onResult(Product product);
    }
}
