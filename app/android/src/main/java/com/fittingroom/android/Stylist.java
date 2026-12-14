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
import java.security.GeneralSecurityException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

final class Stylist {
    enum Action {
        INSPECT("inspect"), GARMENT("garment"), LABEL("label"), CHECK("check"), IDEAS("ideas");

        private final String path;

        Action(String path) { this.path = path; }
    }

    private static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private final File pairing;
    private final DeviceKey device;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newFixedThreadPool(2);

    Stylist(MainActivity app) {
        pairing = new File(app.getNoBackupFilesDir(), "companion-paired");
        new File(app.getNoBackupFilesDir(), "chatgpt-pairing").delete();
        device = new DeviceKey(app.getApplicationContext());
    }

    boolean paired() { return pairing.isFile() && device.exists(); }

    void pair(String input, Runnable connected, Consumer<String> error) {
        String code = input.trim().toLowerCase(Locale.ROOT);
        if (!code.matches("[0-9a-f]{32}")) {
            error.accept("Enter the 32-character pairing code.");
            return;
        }
        worker.execute(() -> {
            try {
                JSONObject body = new JSONObject().put("code", code).put("key", device.provision());
                if (!request("/pair", body, 8000).optBoolean("paired")) throw new IOException();
                pairing.createNewFile();
                main.post(connected);
            } catch (ServiceError failure) {
                String message = failure.status == 401 ? "Code expired or invalid. Generate a new code." : failure.getMessage();
                main.post(() -> error.accept(message));
            } catch (GeneralSecurityException | IOException | JSONException failure) {
                main.post(() -> error.accept("Couldn’t pair. Check the companion and try again."));
            }
        });
    }

    void close() { worker.shutdownNow(); }

    void check(Runnable connected, BiConsumer<String, Boolean> error) {
        worker.execute(() -> {
            try {
                if (!request("/status", new JSONObject(), 15000).optBoolean("connected")) {
                    throw new IOException("Restart the companion and check again.");
                }
                main.post(connected);
            } catch (IOException failure) {
                boolean needsPairing = (failure instanceof ServiceError && ((ServiceError) failure).status == 401)
                    || failure.getCause() instanceof GeneralSecurityException;
                main.post(() -> error.accept(failure.getMessage(), needsPairing));
            }
        });
    }

    void ask(Action action, JSONObject data, Consumer<JSONObject> result, Consumer<String> error) {
        worker.execute(() -> {
            try {
                if (!paired()) throw new IOException("Pair this phone with the companion.");
                JSONObject response = request("/" + action.path, data, 130000);
                main.post(() -> result.accept(response));
            } catch (IOException failure) {
                main.post(() -> error.accept(failure.getMessage()));
            }
        });
    }

    private JSONObject request(String path, JSONObject data, int timeout) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(CompanionEndpoint.URL + path).openConnection();
        try {
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(timeout);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setDoOutput(true);
            byte[] body = data.toString().getBytes(StandardCharsets.UTF_8);
            device.authenticate(connection, path, body);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = connection.getOutputStream()) { out.write(body); }
            int status = connection.getResponseCode();
            try (InputStream input = status == 200 ? connection.getInputStream() : connection.getErrorStream()) {
                JSONObject response = readResponse(input);
                if (status != 200) throw new ServiceError(status, response.optString("error", "ChatGPT couldn’t respond. Try again."));
                return response;
            }
        } catch (ServiceError error) {
            throw error;
        } catch (GeneralSecurityException error) {
            throw new IOException("Couldn’t use the device key. Pair this phone again.", error);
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
        final int status;
        ServiceError(int status, String message) {
            super(message);
            this.status = status;
        }
    }
}
