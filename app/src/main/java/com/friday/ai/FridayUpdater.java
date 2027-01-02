package com.friday.ai;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Downloads only releases matching a pinned signer and a published SHA-256. */
final class FridayUpdater {
    private static final String MANIFEST_URL = "https://github.com/sameersk2808-max/FRIDAY-AI/releases/latest/download/update-manifest.json";
    private static final String APK_URL = "https://github.com/sameersk2808-max/FRIDAY-AI/releases/latest/download/friday-release.apk";
    private FridayUpdater() {}

    static void checkAndInstall(Activity activity, Consumer<String> report) {
        new Thread(() -> {
            File apk = new File(activity.getCacheDir(), "friday-update.apk");
            try {
                String pinned = BuildConfig.FRIDAY_SIGNING_CERT_SHA256 == null ? "" : BuildConfig.FRIDAY_SIGNING_CERT_SHA256.trim().toLowerCase(Locale.ROOT);
                if (!pinned.matches("[0-9a-f]{64}")) throw new Exception("Updater is locked until a fixed release signing certificate is configured.");
                JSONObject manifest = getJson(MANIFEST_URL);
                if (!"com.friday.ai".equals(manifest.optString("package_name"))) throw new Exception("Update package identity mismatch.");
                long version = manifest.optLong("version_code", -1);
                PackageInfo current = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
                long installed = Build.VERSION.SDK_INT >= 28 ? current.getLongVersionCode() : current.versionCode;
                if (version <= installed) { post(activity, report, "FRIDAY is already up to date."); return; }
                String expectedHash = manifest.optString("sha256", "").toLowerCase(Locale.ROOT);
                String manifestCert = manifest.optString("signing_certificate_sha256", "").toLowerCase(Locale.ROOT);
                if (!expectedHash.matches("[0-9a-f]{64}") || !pinned.equals(manifestCert)) throw new Exception("Update manifest signing identity is invalid.");
                download(APK_URL, apk);
                if (!expectedHash.equals(sha256(apk))) throw new Exception("APK SHA-256 verification failed; update blocked.");
                verifyApkSigner(activity, apk, pinned);
                post(activity, report, "Update verified. Opening Android's installer confirmation…");
                activity.runOnUiThread(() -> installWithSystemConfirmation(activity, apk, report));
            } catch (Exception e) {
                String message = e.getMessage() == null ? "Update check failed." : e.getMessage();
                post(activity, report, "Update blocked: " + message);
            }
        }).start();
    }

    private static JSONObject getJson(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(15000); connection.setReadTimeout(15000);
        connection.setRequestProperty("Accept", "application/json");
        try (InputStream in = connection.getInputStream(); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] data = new byte[4096]; int count;
            while ((count = in.read(data)) != -1) { if (out.size() + count > 65536) throw new Exception("Manifest too large."); out.write(data, 0, count); }
            return new JSONObject(out.toString("UTF-8"));
        } finally { connection.disconnect(); }
    }

    private static void download(String address, File destination) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(20000); connection.setReadTimeout(30000);
        try (InputStream in = connection.getInputStream(); java.io.FileOutputStream out = new java.io.FileOutputStream(destination)) {
            byte[] data = new byte[8192]; int count; long total = 0;
            while ((count = in.read(data)) != -1) { total += count; if (total > 250L * 1024L * 1024L) throw new Exception("APK exceeds the 250 MB safety limit."); out.write(data, 0, count); }
            out.getFD().sync();
        } finally { connection.disconnect(); }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) { byte[] b = new byte[8192]; int n; while ((n = in.read(b)) != -1) digest.update(b, 0, n); }
        return hex(digest.digest());
    }

    private static void verifyApkSigner(Context context, File apk, String expected) throws Exception {
        PackageManager pm = context.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (info == null || info.signingInfo == null) throw new Exception("APK signature metadata missing.");
        android.content.pm.Signature[] signers = info.signingInfo.getApkContentsSigners();
        if (signers == null || signers.length != 1) throw new Exception("Unexpected APK signer count.");
        String actual = hex(MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray()));
        if (!expected.equals(actual)) throw new Exception("APK signing certificate mismatch; update blocked.");
        if (!context.getPackageName().equals(info.packageName)) throw new Exception("APK package name mismatch.");
    }

    private static void installWithSystemConfirmation(Activity activity, File apk, Consumer<String> report) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
                activity.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:" + activity.getPackageName())));
                report.accept("Allow FRIDAY to install updates in Android settings, then tap Check for updates again.");
                return;
            }
            PackageInstaller installer = activity.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(activity.getPackageName());
            int sessionId = installer.createSession(params);
            try (PackageInstaller.Session session = installer.openSession(sessionId);
                 InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("friday-release.apk", 0, apk.length())) {
                byte[] data = new byte[8192]; int n;
                while ((n = in.read(data)) != -1) out.write(data, 0, n);
                session.fsync(out);
                Intent result = new Intent(activity, MainActivity.class).setAction("com.friday.ai.UPDATE_INSTALL_RESULT");
                PendingIntent pending = PendingIntent.getActivity(activity, sessionId, result,
                        PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
                session.commit(pending.getIntentSender());
            }
        } catch (Exception e) { report.accept("Could not start Android installer: " + e.getMessage()); }
    }

    private static void post(Activity activity, Consumer<String> report, String message) {
        activity.runOnUiThread(() -> report.accept(message));
    }
    private static String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder();
        for (byte b : bytes) s.append(String.format(Locale.ROOT, "%02x", b & 255));
        return s.toString();
    }
}