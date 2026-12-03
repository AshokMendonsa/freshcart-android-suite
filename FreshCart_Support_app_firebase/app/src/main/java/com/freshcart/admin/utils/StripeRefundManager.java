package com.freshcart.admin.utils;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import org.json.JSONObject;

import java.io.IOException;

import com.freshcart.admin.BuildConfig;

/**
 * StripeRefundManager
 *
 * Handles issuing refunds via the Stripe REST API using the secret key.
 * Only used in the FreshCart Support (admin) app.
 *
 * Secret key usage is acceptable in an internal admin app.
 * For a public-facing app, always use a backend server.
 */
public class StripeRefundManager {

    private static final String STRIPE_REFUNDS_URL = "https://api.stripe.com/v1/refunds";
    private static final MediaType FORM_TYPE = MediaType.parse("application/x-www-form-urlencoded");

    private static final OkHttpClient client = new OkHttpClient();

    public interface RefundCallback {
        void onSuccess(String refundId);
        void onFailure(String error);
    }

    /**
     * Issues a full refund for the given PaymentIntent ID.
     */
    public static void issueFullRefund(String paymentIntentId, String reason, RefundCallback callback) {
        String bodyStr = "payment_intent=" + paymentIntentId + "&reason=" + reason;
        executeRefund(bodyStr, callback);
    }

    /**
     * Issues a partial refund for the given PaymentIntent ID.
     *
     * @param amountInPaise Partial refund amount in INR paise (e.g. ₹150 = 15000)
     */
    public static void issuePartialRefund(String paymentIntentId, int amountInPaise, String reason, RefundCallback callback) {
        String bodyStr = "payment_intent=" + paymentIntentId
                + "&amount=" + amountInPaise
                + "&reason=" + reason;
        executeRefund(bodyStr, callback);
    }

    private static void executeRefund(String bodyStr, RefundCallback callback) {
        RequestBody body = RequestBody.create(bodyStr, FORM_TYPE);

        Request request = new Request.Builder()
                .url(STRIPE_REFUNDS_URL)
                .addHeader("Authorization", "Bearer " + BuildConfig.STRIPE_SECRET_KEY)
                .post(body)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onFailure("Network error: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                if (response.isSuccessful()) {
                    try {
                        JSONObject json = new JSONObject(responseBody);
                        String refundId = json.getString("id");
                        String status = json.optString("status", "unknown");
                        if ("succeeded".equals(status) || "pending".equals(status)) {
                            callback.onSuccess(refundId);
                        } else {
                            callback.onFailure("Refund status: " + status);
                        }
                    } catch (Exception e) {
                        callback.onFailure("Parse error: " + e.getMessage());
                    }
                } else {
                    try {
                        JSONObject errorJson = new JSONObject(responseBody);
                        JSONObject errorObj = errorJson.optJSONObject("error");
                        String msg = errorObj != null ? errorObj.optString("message", "Stripe error") : "Stripe error";
                        callback.onFailure(msg);
                    } catch (Exception e) {
                        callback.onFailure("Stripe API error (" + response.code() + ")");
                    }
                }
            }
        });
    }
}
