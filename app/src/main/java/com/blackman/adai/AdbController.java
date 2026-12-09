package com.blackman.adai;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import moe.shizuku.manager.adb.AdbClient;
import moe.shizuku.manager.adb.AdbKey;
import moe.shizuku.manager.adb.AdbPairingClient;
import moe.shizuku.manager.adb.PreferenceAdbKeyStore;

/** Owns the app's embedded Wireless ADB pairing, TLS transport and shell session. */
public final class AdbController {
    public interface Listener {
        void onStatus(String status);
        void onPairingPort(int port);
        void onConnectPort(int port);
        void onShellOutput(String output);
    }
    public interface CommandCallback { void onResult(String output, Throwable error); }
    private static volatile AdbController instance;
    private final Context app;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private volatile Listener listener;
    private volatile AdbDiscovery pairingDiscovery, connectDiscovery;
    private volatile int pairingPort = -1, connectPort = -1, connectedPort = -1;
    private volatile boolean connected;
    private volatile AdbClient client;
    private volatile AdbKey key;
    private volatile long lastAutoConnectAttempt;

    private AdbController(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("adai", Context.MODE_PRIVATE);
    }
    public static AdbController getInstance(Context context) {
        if (instance == null) synchronized (AdbController.class) {
            if (instance == null) instance = new AdbController(context);
        }
        return instance;
    }
    public boolean isConnected() { return connected && client != null; }
    public boolean isPaired() { return prefs.getBoolean("adb_paired", false); }

    public synchronized void startDiscovery(Listener newListener) {
        if (newListener != null) listener = newListener;
        if (pairingDiscovery == null) pairingDiscovery = new AdbDiscovery(app, "_adb-tls-pairing._tcp", port -> {
            pairingPort = port; Listener l = listener;
            if (l != null) main.post(() -> l.onPairingPort(port));
        });
        if (connectDiscovery == null) connectDiscovery = new AdbDiscovery(app, "_adb-tls-connect._tcp", port -> {
            connectPort = port; Listener l = listener;
            if (l != null) main.post(() -> l.onConnectPort(port));
            if (port > 0 && isPaired() && !isConnected()) {
                long now = SystemClock.elapsedRealtime();
                if (now - lastAutoConnectAttempt > 4000) {
                    lastAutoConnectAttempt = now;
                    io.execute(() -> { try { connectNow(port); }
                        catch (Throwable error) { notifyStatus("Otomatik ADB bağlantısı kurulamadı: " + explain(error)); } });
                }
            }
        });
        main.post(() -> {
            try { pairingDiscovery.start(); connectDiscovery.start(); notifyStatus("Kablosuz ADB servisleri aranıyor…"); }
            catch (Throwable error) { notifyStatus("ADB keşfi başlatılamadı: " + explain(error)); }
        });
    }

    public void pair(String code, int manualPort) {
        String pin = code == null ? "" : code.trim();
        int port = manualPort > 0 ? manualPort : pairingPort;
        if (!pin.matches("[0-9]{6}")) { notifyStatus("Eşleştirme kodu 6 haneli olmalı."); return; }
        if (port < 1 || port > 65535) { notifyStatus("Eşleştirme portu bulunamadı. Kablosuz hata ayıklamayı açıp tekrar ara."); return; }
        io.execute(() -> {
            notifyStatus("ADB eşleştirmesi yapılıyor…");
            try {
                AdbKey adbKey = getKey();
                boolean success;
                try (AdbPairingClient pairing = new AdbPairingClient("127.0.0.1", port, pin, adbKey)) {
                    success = pairing.start();
                }
                if (!success) throw new IOException("Eşleştirme protokolü tamamlanamadı.");
                prefs.edit().putBoolean("adb_paired", true).putInt("adb_pair_port", port).apply();
                notifyStatus("Eşleştirme başarılı. ADB bağlantı portu bekleniyor…");
                int targetPort = connectPort;
                if (targetPort > 0) connectNow(targetPort);
            } catch (Throwable error) { notifyStatus("Eşleştirme başarısız: " + explain(error)); }
        });
    }
    public void connect(int manualPort) {
        int port = manualPort > 0 ? manualPort : connectPort;
        if (port < 1 || port > 65535) { notifyStatus("ADB bağlantı portu bulunamadı. Kablosuz hata ayıklama ekranını yenile."); return; }
        io.execute(() -> { try { connectNow(port); }
            catch (Throwable error) { notifyStatus("ADB bağlantısı kurulamadı: " + explain(error)); } });
    }
    private synchronized AdbKey getKey() throws Exception {
        if (key == null) key = new AdbKey(new PreferenceAdbKeyStore(prefs), "BlackMan Ad AI");
        return key;
    }
    private void connectNow(int port) throws Exception {
        if (isConnected() && connectedPort == port) { notifyStatus("ADB zaten bağlı • 127.0.0.1:" + port); return; }
        notifyStatus("ADB bağlantısı kuruluyor • 127.0.0.1:" + port);
        closeClient();
        AdbClient candidate = new AdbClient("127.0.0.1", port, getKey());
        boolean accepted = false;
        try {
            candidate.connect();
            StringBuilder proof = new StringBuilder();
            candidate.shellCommand("echo BLACKMAN_ADB_OK; getprop ro.build.version.release; getprop ro.product.model", bytes -> {
                proof.append(new String(bytes, StandardCharsets.UTF_8)); return kotlin.Unit.INSTANCE;
            });
            client = candidate; connected = true; connectedPort = port; accepted = true;
            prefs.edit().putInt("adb_connect_port", port).apply();
            Listener l = listener;
            if (l != null) { String result = proof.toString().trim(); main.post(() -> l.onShellOutput(result.isEmpty() ? "ADB bağlantı testi başarılı." : result)); }
            notifyStatus("ADB BAĞLI • 127.0.0.1:" + port);
        } finally {
            if (!accepted) { try { candidate.close(); } catch (Throwable ignored) {} client = null; connected = false; connectedPort = -1; }
        }
    }
    public void runShell(String command, CommandCallback callback) {
        String cmd = command == null ? "" : command.trim();
        if (cmd.isEmpty()) { deliver(callback, "", new IllegalArgumentException("Komut boş olamaz.")); return; }
        if (cmd.length() > 700) { deliver(callback, "", new IllegalArgumentException("Komut en fazla 700 karakter olabilir.")); return; }
        io.execute(() -> {
            try {
                if (!isConnected()) {
                    int port = connectPort > 0 ? connectPort : prefs.getInt("adb_connect_port", -1);
                    if (!isPaired() || port < 1) throw new IOException("Önce kablosuz ADB eşleştirmesi yap.");
                    connectNow(port);
                }
                AdbClient active = client;
                if (active == null) throw new IOException("ADB oturumu kapalı.");
                StringBuilder output = new StringBuilder();
                active.shellCommand(cmd, bytes -> { output.append(new String(bytes, StandardCharsets.UTF_8)); return kotlin.Unit.INSTANCE; });
                String result = output.toString();
                Listener l = listener;
                if (l != null) main.post(() -> l.onShellOutput(result.isEmpty() ? "(Komut tamamlandı, çıktı yok.)" : result));
                deliver(callback, result, null);
            } catch (Throwable error) { closeClient(); deliver(callback, "", error); notifyStatus("ADB oturumu koptu: " + explain(error)); }
        });
    }
    public void sendBack(Runnable fallback) {
        if (!isConnected()) { if (fallback != null) fallback.run(); return; }
        runShell("input keyevent 4", (output, error) -> { if (error != null && fallback != null) fallback.run(); });
    }
    public void disconnect() {
        io.execute(() -> { closeClient(); notifyStatus("ADB bağlantısı kesildi. Eşleştirme anahtarı korundu."); });
    }
    private synchronized void closeClient() {
        AdbClient old = client; client = null; connected = false; connectedPort = -1;
        if (old != null) try { old.close(); } catch (Throwable ignored) {}
    }
    private void deliver(CommandCallback callback, String output, Throwable error) {
        if (callback != null) main.post(() -> callback.onResult(output, error));
    }
    private void notifyStatus(String status) {
        Store.log(app, "ADB: " + status); Listener l = listener;
        if (l != null) main.post(() -> l.onStatus(status));
    }
    private static String explain(Throwable error) {
        if (error == null) return "Bilinmeyen hata";
        String message = error.getMessage();
        if (message != null && !message.trim().isEmpty()) return message;
        String name = error.getClass().getSimpleName();
        if (name.contains("InvalidPairingCode")) return "Eşleştirme kodu yanlış veya süresi dolmuş.";
        if (name.contains("ConnectException")) return "Porta bağlanılamadı. Kablosuz hata ayıklama açık mı?";
        return name.isEmpty() ? error.toString() : name;
    }
}
