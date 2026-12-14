package com.fittingroom.android;

import android.content.Context;
import android.content.pm.PackageManager;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.security.keystore.StrongBoxUnavailableException;
import android.util.Base64;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;

final class DeviceKey {
    private static final String ALIAS = "fitting-room.device.v1";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final Context context;

    DeviceKey(Context context) { this.context = context; }

    private KeyStore store() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        return store;
    }

    boolean exists() {
        try { return store().containsAlias(ALIAS); }
        catch (GeneralSecurityException | IOException error) { return false; }
    }

    synchronized String provision() throws GeneralSecurityException, IOException {
        KeyStore store = store();
        if (!store.containsAlias(ALIAS)) {
            boolean strongBox = context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE);
            try { generate(strongBox); }
            catch (StrongBoxUnavailableException error) {
                if (!strongBox) throw error;
                generate(false);
            }
        }
        return Base64.encodeToString(store.getCertificate(ALIAS).getPublicKey().getEncoded(), Base64.NO_WRAP);
    }

    private void generate(boolean strongBox) throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore");
        generator.initialize(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setIsStrongBoxBacked(strongBox)
            .build());
        generator.generateKeyPair();
    }

    void authenticate(HttpURLConnection connection, String path, byte[] body)
            throws GeneralSecurityException, IOException {
        KeyStore.PrivateKeyEntry entry = (KeyStore.PrivateKeyEntry) store().getEntry(ALIAS, null);
        if (entry == null) throw new IOException("Pair this phone with the companion.");
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        String device = hex(sha256.digest(entry.getCertificate().getPublicKey().getEncoded()));
        String timestamp = Long.toString(System.currentTimeMillis() / 1000);
        byte[] nonceBytes = new byte[16];
        RANDOM.nextBytes(nonceBytes);
        String nonce = hex(nonceBytes);
        String message = String.join("\n", "fitting-room-v1", "POST", path, device, timestamp, nonce, hex(sha256.digest(body)));
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(entry.getPrivateKey());
        signer.update(message.getBytes(StandardCharsets.US_ASCII));
        connection.setRequestProperty("X-Device", device);
        connection.setRequestProperty("X-Timestamp", timestamp);
        connection.setRequestProperty("X-Nonce", nonce);
        connection.setRequestProperty("X-Signature", Base64.encodeToString(signer.sign(), Base64.NO_WRAP));
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(Character.forDigit((value & 0xff) >>> 4, 16));
            result.append(Character.forDigit(value & 0xf, 16));
        }
        return result.toString();
    }
}
