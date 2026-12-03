package com.example.freshcart.utils

import android.content.Context
import android.content.SharedPreferences
import com.example.freshcart.firebase.UserRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.util.HashSet

/**
 * Universal manager for handling Wishlist state across all activities and adapters.
 * Ensures instant in-memory response, offline-capable SharedPreferences cache,
 * and reliable bi-directional Firestore cloud sync via SetOptions.merge().
 */
object WishlistManager {

    private const val PREFS_NAME = "freshcart_wishlist_prefs"
    private const val KEY_WISHLIST_SET = "saved_wishlist_ids"

    private val inMemoryWishlist = mutableSetOf<String>()
    private var isInitialized = false
    private val listeners = mutableListOf<() -> Unit>()
    private var firestoreListener: ListenerRegistration? = null

    @JvmStatic
    fun init(context: Context) {
        if (!isInitialized) {
            val prefs = getPrefs(context)
            val saved = prefs.getStringSet(KEY_WISHLIST_SET, emptySet()) ?: emptySet()
            synchronized(inMemoryWishlist) {
                inMemoryWishlist.clear()
                inMemoryWishlist.addAll(saved)
            }
            isInitialized = true
        }
        startFirestoreSync(context)
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    @JvmStatic
    fun getUid(context: Context): String {
        val authUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
        if (authUid.isNotEmpty()) return authUid
        val sessionUid = SessionManager(context).firebaseUid ?: ""
        if (sessionUid.isNotEmpty()) return sessionUid
        val numId = SessionManager(context).userId
        return if (numId > 0) numId.toString() else "guest_user"
    }

    @JvmStatic
    fun isWishlisted(context: Context, productId: String?): Boolean {
        if (productId.isNullOrEmpty()) return false
        init(context)
        synchronized(inMemoryWishlist) {
            return inMemoryWishlist.contains(productId)
        }
    }

    @JvmStatic
    fun getWishlistIds(context: Context): List<String> {
        init(context)
        synchronized(inMemoryWishlist) {
            return inMemoryWishlist.toList()
        }
    }

    @JvmStatic
    @JvmOverloads
    fun addToWishlist(context: Context, productId: String?, onComplete: ((Boolean) -> Unit)? = null) {
        if (productId.isNullOrEmpty()) {
            onComplete?.invoke(false)
            return
        }
        init(context)
        synchronized(inMemoryWishlist) {
            inMemoryWishlist.add(productId)
        }
        saveToPrefs(context)
        notifyListeners()

        val uid = getUid(context)
        if (uid.isNotEmpty() && uid != "guest_user") {
            UserRepository.addToWishlist(uid, productId, {
                onComplete?.invoke(true)
            }, {
                onComplete?.invoke(false)
            })
        } else {
            onComplete?.invoke(true)
        }
    }

    @JvmStatic
    @JvmOverloads
    fun removeFromWishlist(context: Context, productId: String?, onComplete: ((Boolean) -> Unit)? = null) {
        if (productId.isNullOrEmpty()) {
            onComplete?.invoke(false)
            return
        }
        init(context)
        synchronized(inMemoryWishlist) {
            inMemoryWishlist.remove(productId)
        }
        saveToPrefs(context)
        notifyListeners()

        val uid = getUid(context)
        if (uid.isNotEmpty() && uid != "guest_user") {
            UserRepository.removeFromWishlist(uid, productId, {
                onComplete?.invoke(true)
            }, {
                onComplete?.invoke(false)
            })
        } else {
            onComplete?.invoke(true)
        }
    }

    @JvmStatic
    @JvmOverloads
    fun toggleWishlist(context: Context, productId: String?, onComplete: ((Boolean) -> Unit)? = null) {
        if (productId.isNullOrEmpty()) return
        if (isWishlisted(context, productId)) {
            removeFromWishlist(context, productId) {
                onComplete?.invoke(false)
            }
        } else {
            addToWishlist(context, productId) {
                onComplete?.invoke(true)
            }
        }
    }

    @JvmStatic
    fun addListener(listener: () -> Unit) {
        synchronized(listeners) {
            listeners.add(listener)
        }
    }

    @JvmStatic
    fun removeListener(listener: () -> Unit) {
        synchronized(listeners) {
            listeners.remove(listener)
        }
    }

    private fun notifyListeners() {
        val copy = synchronized(listeners) { ArrayList(listeners) }
        for (l in copy) {
            try {
                l.invoke()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun saveToPrefs(context: Context) {
        val prefs = getPrefs(context)
        synchronized(inMemoryWishlist) {
            prefs.edit().putStringSet(KEY_WISHLIST_SET, HashSet(inMemoryWishlist)).apply()
        }
    }

    @JvmStatic
    fun startFirestoreSync(context: Context) {
        val uid = getUid(context)
        if (uid.isEmpty() || uid == "guest_user") return

        firestoreListener?.remove()
        firestoreListener = FirebaseFirestore.getInstance().collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null && snapshot.exists()) {
                    val list = snapshot.get("wishlistProductIds") as? List<*>
                    if (list != null) {
                        val ids = list.filterIsInstance<String>()
                        var isDifferent = false
                        synchronized(inMemoryWishlist) {
                            val currentSet = HashSet(inMemoryWishlist)
                            val newSet = HashSet(ids)
                            if (currentSet != newSet) {
                                inMemoryWishlist.clear()
                                inMemoryWishlist.addAll(newSet)
                                isDifferent = true
                            }
                        }
                        if (isDifferent) {
                            saveToPrefs(context)
                            notifyListeners()
                        }
                    }
                }
            }
    }
}
