package com.rseeliyur.caelum.util;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.rseeliyur.caelum.BuildConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AppUpdateManager {
    private static final String TAG = "AppUpdateManager";
    private static final String RELEASE_API =
            "https://api.github.com/repos/Raghul-EDS/Caelum/releases/latest";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AppUpdateManager() {}

    private static final class Release {
        final String version;
        final String downloadUrl;
        final String releaseUrl;

        Release(String version, String downloadUrl, String releaseUrl) {
            this.version = version;
            this.downloadUrl = downloadUrl;
            this.releaseUrl = releaseUrl;
        }
    }

    public static void promptIfAvailable(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        EXECUTOR.execute(() -> {
            try {
                Release release = findLatestRelease();
                if (release != null) {
                    MAIN.post(() -> showUpdatePrompt(activity, release));
                }
            } catch (Exception e) {
                Logger.w(TAG, "Could not check for an app update: " + e.getMessage());
            }
        });
    }

    private static Release findLatestRelease() throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(RELEASE_API).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("User-Agent", "Caelum-Android-Updater");
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("GitHub returned HTTP " + connection.getResponseCode());
            }
            byte[] body;
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int read;
                while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                body = output.toByteArray();
            }
            JSONObject release = new JSONObject(new String(body, StandardCharsets.UTF_8));
            String tag = release.optString("tag_name", "");
            String version = tag.startsWith("v") ? tag.substring(1) : tag;
            if (compareVersions(version, BuildConfig.VERSION_NAME) <= 0) return null;

            JSONArray assets = release.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset != null && "app-debug.apk".equals(asset.optString("name"))) {
                        String url = asset.optString("browser_download_url", "");
                        if (url.startsWith("https://github.com/")) {
                            String releaseUrl = release.optString("html_url", "");
                            if (releaseUrl.startsWith("https://github.com/")) {
                                return new Release(version, url, releaseUrl);
                            }
                            return new Release(version, url, "https://github.com/Raghul-EDS/Caelum/releases/latest");
                        }
                    }
                }
            }
            throw new IllegalStateException("Latest release does not contain app-debug.apk");
        } finally {
            connection.disconnect();
        }
    }

    private static int compareVersions(String left, String right) {
        String[] leftParts = left.split("[.-]");
        String[] rightParts = right.split("[.-]");
        try {
            for (int i = 0; i < Math.max(leftParts.length, rightParts.length); i++) {
                int l = i < leftParts.length ? Integer.parseInt(leftParts[i]) : 0;
                int r = i < rightParts.length ? Integer.parseInt(rightParts[i]) : 0;
                if (l != r) return Integer.compare(l, r);
            }
        } catch (NumberFormatException e) {
            return left.compareToIgnoreCase(right);
        }
        return 0;
    }

    private static void showUpdatePrompt(Activity activity, Release release) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new MaterialAlertDialogBuilder(activity)
                .setTitle("Caelum update available")
                .setMessage("Version " + release.version + " is ready. Update now to get the latest fixes.")
                .setPositiveButton("Download update", (dialog, which) -> downloadUpdate(activity, release))
                .setNeutralButton("Release notes", (dialog, which) -> activity.startActivity(
                        new Intent(Intent.ACTION_VIEW, Uri.parse(release.releaseUrl))))
                .setNegativeButton("Later", null)
                .show();
    }

    private static void downloadUpdate(Activity activity, Release release) {
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * activity.getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        TextView status = new TextView(activity);
        status.setText("Downloading version " + release.version + "…");
        LinearProgressIndicator progress = new LinearProgressIndicator(activity);
        progress.setIndeterminate(true);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        progressParams.topMargin = padding / 2;
        content.addView(status);
        content.addView(progress, progressParams);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("Updating Caelum")
                .setView(content)
                .setCancelable(false)
                .show();

        EXECUTOR.execute(() -> {
            File apk = null;
            Exception failure = null;
            try {
                apk = downloadApk(activity, release);
                verifyUpdateApk(activity, apk);
            } catch (Exception e) {
                failure = e;
            }
            File downloaded = apk;
            Exception downloadFailure = failure;
            MAIN.post(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                dialog.dismiss();
                if (downloadFailure != null) {
                    Logger.e(TAG, "Update download or verification failed", downloadFailure);
                    new MaterialAlertDialogBuilder(activity)
                            .setTitle("Update could not be installed")
                            .setMessage(downloadFailure.getMessage() != null
                                    ? downloadFailure.getMessage() : "Download failed. Try again later.")
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                    return;
                }
                installApk(activity, downloaded);
            });
        });
    }

    private static File downloadApk(Activity activity, Release release) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(release.downloadUrl).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", "Caelum-Android-Updater");
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("APK download returned HTTP " + connection.getResponseCode());
            }
            int contentLength = connection.getContentLength();
            if (contentLength > 150 * 1024 * 1024) {
                throw new IllegalStateException("APK download is unexpectedly large.");
            }
            File directory = new File(activity.getCacheDir(), "updates");
            if (!directory.exists() && !directory.mkdirs()) {
                throw new IllegalStateException("Could not create the update cache.");
            }
            File apk = new File(directory, "caelum-v" + release.version + ".apk");
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(apk)) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                long total = 0;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > 150L * 1024 * 1024) {
                        throw new IllegalStateException("APK download exceeded the size limit.");
                    }
                    output.write(buffer, 0, read);
                }
            }
            return apk;
        } finally {
            connection.disconnect();
        }
    }

    private static void verifyUpdateApk(Activity activity, File apk) throws Exception {
        PackageManager manager = activity.getPackageManager();
        PackageInfo installed = manager.getPackageInfo(activity.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        PackageInfo update = manager.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (update == null || !activity.getPackageName().equals(update.packageName)) {
            throw new IllegalStateException("The downloaded APK is not the Caelum app.");
        }
        if (update.getLongVersionCode() <= installed.getLongVersionCode()) {
            throw new IllegalStateException("The downloaded APK is not a newer app version.");
        }
        if (update.signingInfo == null || installed.signingInfo == null
                || !Arrays.equals(installed.signingInfo.getApkContentsSigners(),
                update.signingInfo.getApkContentsSigners())) {
            throw new IllegalStateException("This APK was signed with a different release key and cannot safely replace this installation.");
        }
    }

    private static void installApk(Activity activity, File apk) {
        if (android.os.Build.VERSION.SDK_INT >= 26
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "Allow Caelum to install updates, then open the app and try again.",
                    Toast.LENGTH_LONG).show();
            Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(settings);
            return;
        }
        Uri apkUri = FileProvider.getUriForFile(activity,
                "com.rseeliyur.caelum.fileprovider", apk);
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(apkUri, "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(install);
    }
}
