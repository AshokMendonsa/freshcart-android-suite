package com.freshcart.admin.ui.utils;

import android.os.Handler;
import android.os.Looper;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LinkResolver {
    public interface ResolveCallback {
        void onResolved(String directUrl);
    }

    public static void resolveIfNecessary(String urlString, ResolveCallback callback) {
        if (urlString == null || urlString.isEmpty()) {
            callback.onResolved(urlString);
            return;
        }

        // Handle Google Images search result links
        if (urlString.contains("google.com/imgres") || urlString.contains("imgurl=")) {
            try {
                URL parsedUrl = new URL(urlString);
                String query = parsedUrl.getQuery();
                if (query != null) {
                    for (String param : query.split("&")) {
                        if (param.startsWith("imgurl=")) {
                            String encodedImgUrl = param.substring(7);
                            String decodedUrl = URLDecoder.decode(encodedImgUrl, "UTF-8");
                            callback.onResolved(decodedUrl);
                            return;
                        }
                    }
                }
            } catch(Exception e) {
                e.printStackTrace();
            }
        }

        if (!urlString.contains("share.google") && !urlString.contains("goo.gl")) {
            callback.onResolved(urlString);
            return;
        }

        new Thread(() -> {
            try {
                URL url = new URL(urlString);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                conn.connect();

                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                String line;
                String ogImage = null;
                Pattern pattern = Pattern.compile("og:image.*?content=\"([^\"]+)\"");
                
                while ((line = reader.readLine()) != null) {
                    Matcher m = pattern.matcher(line);
                    if (m.find()) {
                        ogImage = m.group(1);
                        break;
                    }
                }
                reader.close();

                final String finalUrl = (ogImage != null) ? ogImage : urlString;
                new Handler(Looper.getMainLooper()).post(() -> callback.onResolved(finalUrl));

            } catch (Exception e) {
                e.printStackTrace();
                new Handler(Looper.getMainLooper()).post(() -> callback.onResolved(urlString));
            }
        }).start();
    }
}
