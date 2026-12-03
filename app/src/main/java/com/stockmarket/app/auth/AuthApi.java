package com.stockmarket.app.auth;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.stockmarket.app.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Client for the Member 1 backend APIs: /api/auth/* and /api/watchlist.
 * Same pattern as AnalyticsApi: HttpURLConnection on a background thread,
 * results delivered on the main thread. The base URL comes from
 * R.string.api_base_url (http://10.0.2.2:8080 on the emulator).
 */
public class AuthApi {

    public interface Callback<T> {
        void onResult(T result);

        void onError(int status, String message);
    }

    /** Response of /api/auth/register and /api/auth/login. */
    public static class AuthResult {
        public final String token;
        public final long expiresInSeconds;
        public final User user;

        AuthResult(String token, long expiresInSeconds, User user) {
            this.token = token;
            this.expiresInSeconds = expiresInSeconds;
            this.user = user;
        }
    }

    /** One row of the backend watchlist. */
    public static class WatchEntry {
        public final String symbol;
        public final String addedAt;

        WatchEntry(String symbol, String addedAt) {
            this.symbol = symbol;
            this.addedAt = addedAt;
        }
    }

    /** HTTP error carrying the status code (401 = token missing/revoked). */
    private static class ApiException extends Exception {
        final int status;

        ApiException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);

    private final String baseUrl;
    private final Handler main = new Handler(Looper.getMainLooper());

    public AuthApi(Context context) {
        String url = context.getString(R.string.api_base_url);
        this.baseUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    // ---------------- Auth ----------------

    public void login(String identifier, String password, Callback<AuthResult> callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("username", identifier); // backend accepts username OR email in this field
                body.put("password", password);
                AuthResult result = parseAuth(request("POST", "/api/auth/login", null, body));
                main.post(() -> callback.onResult(result));
            } catch (ApiException e) {
                main.post(() -> callback.onError(e.status, e.getMessage()));
            } catch (Exception e) {
                main.post(() -> callback.onError(0, "Cannot reach the server. Is the backend running?"));
            }
        });
    }

    public void register(String fullName, String username, String email, String password,
                         Callback<AuthResult> callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("fullName", fullName);
                body.put("username", username);
                body.put("email", email);
                body.put("password", password);
                AuthResult result = parseAuth(request("POST", "/api/auth/register", null, body));
                main.post(() -> callback.onResult(result));
            } catch (ApiException e) {
                main.post(() -> callback.onError(e.status, e.getMessage()));
            } catch (Exception e) {
                main.post(() -> callback.onError(0, "Cannot reach the server. Is the backend running?"));
            }
        });
    }

    public void logout(String token, Callback<String> callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject json = new JSONObject(request("POST", "/api/auth/logout", token, null));
                String message = json.optString("message", "Logged out successfully");
                main.post(() -> callback.onResult(message));
            } catch (ApiException e) {
                main.post(() -> callback.onError(e.status, e.getMessage()));
            } catch (Exception e) {
                main.post(() -> callback.onError(0, "Cannot reach the server."));
            }
        });
    }

    // ---------------- Watchlist ----------------

    public void getWatchlist(String token, Callback<List<WatchEntry>> callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONArray array = new JSONArray(request("GET", "/api/watchlist", token, null));
                List<WatchEntry> entries = new ArrayList<>();
                for (int i = 0; i < array.length(); i++) {
                    JSONObject o = array.getJSONObject(i);
                    entries.add(new WatchEntry(o.getString("symbol"), o.optString("addedAt", "")));
                }
                main.post(() -> callback.onResult(entries));
            } catch (ApiException e) {
                main.post(() -> callback.onError(e.status, e.getMessage()));
            } catch (Exception e) {
                main.post(() -> callback.onError(0, "Cannot reach the server. Is the backend running?"));
            }
        });
    }

    public void addToWatchlist(String token, String symbol, Callback<WatchEntry> callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("symbol", symbol);
                JSONObject o = new JSONObject(request("POST", "/api/watchlist", token, body));
                WatchEntry entry = new WatchEntry(o.getString("symbol"), o.optString("addedAt", ""));
                main.post(() -> callback.onResult(entry));
            } catch (ApiException e) {
                main.post(() -> callback.onError(e.status, e.getMessage()));
            } catch (Exception e) {
                main.post(() -> callback.onError(0, "Cannot reach the server. Is the backend running?"));
            }
        });
    }

    public void removeFromWatchlist(String token, String symbol, Callback<String> callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject json = new JSONObject(request("DELETE", "/api/watchlist/" + symbol, token, null));
                String message = json.optString("message", "Removed from watchlist");
                main.post(() -> callback.onResult(message));
            } catch (ApiException e) {
                main.post(() -> callback.onError(e.status, e.getMessage()));
            } catch (Exception e) {
                main.post(() -> callback.onError(0, "Cannot reach the server. Is the backend running?"));
            }
        });
    }

    // ---------------- HTTP helper ----------------

    private String request(String method, String path, String token, JSONObject body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        try {
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestMethod(method);
            conn.setRequestProperty("Content-Type", "application/json");
            if (token != null && !token.isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }
            if (body != null) {
                conn.setDoOutput(true);
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }
            }
            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String text = readFully(stream);
            if (status >= 400) {
                String message = "Request failed (HTTP " + status + ")";
                try {
                    String backendMessage = new JSONObject(text).optString("error", "");
                    if (!backendMessage.isEmpty()) {
                        message = backendMessage;
                    }
                } catch (Exception ignore) {
                    // response was not JSON, keep the generic message
                }
                throw new ApiException(status, message);
            }
            return text;
        } finally {
            conn.disconnect();
        }
    }

    private static String readFully(InputStream in) throws Exception {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
        }
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static AuthResult parseAuth(String text) throws Exception {
        JSONObject json = new JSONObject(text);
        JSONObject u = json.getJSONObject("user");
        User user = new User(
                u.getLong("id"),
                u.getString("username"),
                u.getString("email"),
                "", // the backend never sends the password hash
                u.optString("fullName", u.getString("username")));
        return new AuthResult(json.getString("token"), json.optLong("expiresInSeconds", 86400), user);
    }
}
