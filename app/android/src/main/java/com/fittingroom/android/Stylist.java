package com.fittingroom.android;

import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

final class Stylist {
    enum Action {
        INSPECT("inspect"), LABEL("label"), CHECK("check"), IDEAS("ideas"), STATUS("status");

        private final String path;

        Action(String path) { this.path = path; }
    }

    private static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private final File pairing;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newFixedThreadPool(2);

    Stylist(MainActivity app) { pairing = new File(app.getNoBackupFilesDir(), "chatgpt-pairing"); }

    boolean paired() { return pairing.isFile(); }

    void close() { worker.shutdownNow(); }

    void check(Runnable connected, Consumer<String> error) {
        ask(Action.STATUS, new JSONObject(), response -> {
            if (response.optBoolean("connected")) connected.run();
            else error.accept("Restart the companion and check again.");
        }, error);
    }

    void ask(Action action, JSONObject data, Consumer<JSONObject> result, Consumer<String> error) {
        worker.execute(() -> {
            try {
                JSONObject response = request(action, data);
                main.post(() -> result.accept(response));
            } catch (IOException failure) {
                main.post(() -> error.accept(failure.getMessage()));
            }
        });
    }

    private JSONObject request(Action action, JSONObject data) throws IOException {
        if (!paired()) throw new IOException("Connect ChatGPT to analyze photos and get outfit ideas.");
        String key;
        try {
            key = new String(Files.readAllBytes(pairing.toPath()), StandardCharsets.US_ASCII).trim();
        } catch (IOException error) {
            throw new IOException("Pair this device with the ChatGPT companion.", error);
        }
        if (!key.matches("[a-f0-9]{64}")) throw new IOException("Pair this device with the ChatGPT companion.");
        HttpURLConnection connection = (HttpURLConnection) new URL("http://127.0.0.1:38471/" + action.path).openConnection();
        try {
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(action == Action.STATUS ? 5000 : 130000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Authorization", "Bearer " + key);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setDoOutput(true);
            byte[] body = data.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = connection.getOutputStream()) { out.write(body); }
            int status = connection.getResponseCode();
            try (InputStream input = status == 200 ? connection.getInputStream() : connection.getErrorStream()) {
                JSONObject response = readResponse(input);
                if (status != 200) throw new ServiceError(response.optString("error", "ChatGPT couldn’t respond. Try again."));
                return response;
            }
        } catch (ServiceError error) {
            throw error;
        } catch (IOException | JSONException error) {
            throw new IOException("Can’t reach ChatGPT. Start the companion and try again.", error);
        } finally {
            connection.disconnect();
        }
    }

    private static JSONObject readResponse(InputStream input) throws IOException, JSONException {
        if (input == null) throw new IOException("Missing companion response");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (count > MAX_RESPONSE_BYTES - bytes.size()) throw new IOException("Companion response too large");
            bytes.write(buffer, 0, count);
        }
        return new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
    }

    private static final class ServiceError extends IOException {
        ServiceError(String message) { super(message); }
    }
}
