package com.yehudashor.catfeeder;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.json.JSONArray;
import org.json.JSONObject;

/** Signed Tuya cloud OpenAPI client (same algorithm as feeder.py). */
final class Tuya {
    final String cid, secret, base, deviceId;
    private String token;
    private long tokenExpires;

    Tuya(JSONObject conf) {
        cid = conf.optString("access_id");
        secret = conf.optString("access_secret");
        base = conf.optString("endpoint", "https://openapi.tuyaeu.com").replaceAll("/+$", "");
        deviceId = conf.optString("device_id");
    }

    /** Tuya data centers the settings page may pick; nothing else is accepted. */
    static final String[] ENDPOINTS = {
        "https://openapi.tuyacn.com", "https://openapi.tuyaus.com", "https://openapi-ueaz.tuyaus.com",
        "https://openapi.tuyaeu.com", "https://openapi-weaz.tuyaeu.com", "https://openapi.tuyain.com",
        "https://openapi-sg.iotbing.com",
    };

    static boolean knownEndpoint(String e) {
        for (String x : ENDPOINTS) if (x.equals(e)) return true;
        return false;
    }

    /** The only place credentials live on the phone: the app's private storage. */
    static File configFile(Context ctx) { return new File(ctx.getFilesDir(), "config.json"); }

    static JSONObject readConfig(Context ctx) throws Exception {
        File f = configFile(ctx);
        if (!f.exists()) return null;
        try {
            return new JSONObject(new String(crypt(false, readAll(f)), StandardCharsets.UTF_8));
        } catch (Exception e) {
            // Unreadable (e.g. copied to a new phone, where the Keystore key did not come along): start over.
            f.delete();
            return null;
        }
    }

    /** The config file is AES-GCM encrypted with a key that never leaves the Android Keystore. */
    private static byte[] crypt(boolean encrypt, byte[] in) throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias("config")) {
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder("config", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            g.generateKey();
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        if (encrypt) {
            c.init(Cipher.ENCRYPT_MODE, ks.getKey("config", null));
            byte[] iv = c.getIV(), ct = c.doFinal(in), out = new byte[12 + ct.length];
            System.arraycopy(iv, 0, out, 0, 12);
            System.arraycopy(ct, 0, out, 12, ct.length);
            return out;
        }
        c.init(Cipher.DECRYPT_MODE, ks.getKey("config", null), new GCMParameterSpec(128, in, 0, 12));
        return c.doFinal(in, 12, in.length - 12);
    }

    static void writeConfig(Context ctx, JSONObject conf) throws Exception {
        File tmp = new File(ctx.getFilesDir(), "config.json.tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(crypt(true, conf.toString().getBytes(StandardCharsets.UTF_8))); }
        if (!tmp.renameTo(configFile(ctx))) throw new Exception("שמירת ההגדרות נכשלה");
    }

    static Tuya load(Context ctx) throws Exception {
        JSONObject conf = readConfig(ctx);
        if (conf == null) throw new Exception("עוד לא הוגדר חיבור");
        Tuya t = new Tuya(conf);
        if (t.cid.isEmpty() || t.secret.isEmpty() || t.deviceId.isEmpty()) throw new Exception("ההגדרות חסרות");
        return t;
    }

    /** Devices linked to this cloud project (via the Smart Life account the project is bound to). */
    JSONArray listDevices() throws Exception {
        TreeMap<String, String> q = new TreeMap<>();
        q.put("size", "50");
        JSONObject r = call("GET", "/v1.0/iot-01/associated-users/devices", q, null);
        JSONArray items = null;
        if (r.optBoolean("success")) {
            JSONObject res = r.optJSONObject("result");
            items = res != null ? res.optJSONArray("devices") : r.optJSONArray("result");
        } else {
            TreeMap<String, String> q2 = new TreeMap<>();
            q2.put("page_size", "20");
            JSONObject r2 = call("GET", "/v2.0/cloud/thing/device", q2, null);
            if (!r2.optBoolean("success")) throw new Exception(describe(r));
            items = r2.optJSONArray("result");
        }
        JSONArray out = new JSONArray();
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject d = items.getJSONObject(i);
            out.put(new JSONObject().put("id", d.optString("id")).put("name", d.optString("name"))
                    .put("category", d.optString("category"))
                    .put("online", d.optBoolean("online", d.optBoolean("isOnline"))));
        }
        return out;
    }

    /** Human hint for the errors people actually hit while setting up. */
    static String describe(JSONObject r) {
        int code = r.optInt("code");
        switch (code) {
            case 1004: return "החתימה שגויה: המפתח הסודי לא נכון (" + code + ")";
            case 1005: case 2017: return "מזהה הגישה לא נכון, או שנבחר מרכז נתונים אחר (" + code + ")";
            case 1010: case 1011: return "ההתחברות פגה, נסה שוב (" + code + ")";
            case 1106: case 28841101: case 28841002:
                return "אין הרשאה: ודא שהשירות של טויה בפרויקט פעיל ולא פג, ושמרכז הנתונים תואם לחשבון (" + code + ")";
            default: return "הבקשה נכשלה (" + code + ")";
        }
    }

    private static byte[] readAll(File f) throws Exception {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int off = 0;
            for (int n; off < b.length && (n = in.read(b, off, b.length - off)) > 0; ) off += n;
            return b;
        }
    }

    /** Text for the user: our own Hebrew messages pass, anything else (system errors) becomes a Hebrew line. */
    static String msg(Throwable e) {
        String m = e.getMessage();
        if (m != null && m.matches("(?s).*[\\u05d0-\\u05ea].*")) return m;
        return e instanceof java.io.IOException ? "אין חיבור לרשת או לטויה" : "שגיאה לא צפויה";
    }

    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }

    static String sha256(byte[] data) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    String hmac(String msg) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return hex(mac.doFinal(msg.getBytes(StandardCharsets.UTF_8))).toUpperCase();
    }

    private JSONObject raw(String method, String path, Map<String, String> query, String body,
                           String accessToken) throws Exception {
        byte[] data = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        TreeMap<String, String> q = new TreeMap<>(query == null ? new TreeMap<>() : query);
        StringBuilder signUrl = new StringBuilder(path), reqUrl = new StringBuilder(base + path);
        String sep = "?";
        for (Map.Entry<String, String> e : q.entrySet()) {
            signUrl.append(sep).append(e.getKey()).append('=').append(e.getValue());
            reqUrl.append(sep).append(URLEncoder.encode(e.getKey(), "UTF-8")).append('=')
                  .append(URLEncoder.encode(e.getValue(), "UTF-8"));
            sep = "&";
        }
        String t = String.valueOf(System.currentTimeMillis());
        String nonce = UUID.randomUUID().toString().replace("-", "");
        String sts = method + "\n" + sha256(data) + "\n\n" + signUrl;
        String tok = accessToken == null ? "" : accessToken;

        HttpURLConnection c = (HttpURLConnection) new URL(reqUrl.toString()).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        c.setRequestMethod(method);
        c.setRequestProperty("client_id", cid);
        c.setRequestProperty("sign", hmac(cid + tok + t + nonce + sts));
        c.setRequestProperty("sign_method", "HMAC-SHA256");
        c.setRequestProperty("t", t);
        c.setRequestProperty("nonce", nonce);
        c.setRequestProperty("lang", "en");
        if (!tok.isEmpty()) c.setRequestProperty("access_token", tok);
        if (data.length > 0) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = c.getOutputStream()) { os.write(data); }
        }
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        if (in != null) {
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) buf.write(b, 0, n);
            in.close();
        }
        String text = buf.toString("UTF-8");
        if (code >= 400) throw new Exception("השרת של טויה החזיר שגיאה (" + code + ")");
        return new JSONObject(text);
    }

    private synchronized String token(boolean force) throws Exception {
        if (!force && token != null && System.currentTimeMillis() < tokenExpires - 60000) return token;
        TreeMap<String, String> q = new TreeMap<>();
        q.put("grant_type", "1");
        JSONObject r = raw("GET", "/v1.0/token", q, null, null);
        if (!r.optBoolean("success")) throw new Exception(describe(r));
        JSONObject res = r.getJSONObject("result");
        token = res.getString("access_token");
        tokenExpires = System.currentTimeMillis() + res.optLong("expire_time", 7200) * 1000;
        return token;
    }

    /** Business call; retries once with a fresh token when the token is rejected. */
    JSONObject call(String method, String path, Map<String, String> query, String body) throws Exception {
        JSONObject r = raw(method, path, query, body, token(false));
        int code = r.optInt("code");
        if (!r.optBoolean("success") && (code == 1010 || code == 1011)) {
            r = raw(method, path, query, body, token(true));
        }
        return r;
    }

    /** Sends one property to the feeder (its DP codes have no standard instruction, so v2.0 properties). */
    JSONObject send(String code, Object value) throws Exception {
        String props = new JSONObject().put(code, value).toString();
        return call("POST", "/v2.0/cloud/thing/" + deviceId + "/shadow/properties/issue", null,
                new JSONObject().put("properties", props).toString());
    }

    JSONObject feed(int portions) throws Exception { return send("feed_publish", portions); }
}
