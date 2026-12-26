package in.indusapps.store;

import android.app.Activity;
import android.app.AlertDialog;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

/**
 * INDUS APPS Store — Android app.
 * The store itself lives on the website, so every store update reaches
 * the app instantly. This shell adds what a browser cannot: downloads
 * that install from inside the store.
 */
public class MainActivity extends Activity {

    private static final String STORE_URL = "https://szoyeb84.github.io/Indus-apps-store/";
    private static final String STORE_HOST = "szoyeb84.github.io";

    private WebView webView;
    private ProgressBar progressBar;
    private long downloadId = -1;
    private AlertDialog downloadDialog;
    private ProgressBar downloadBar;
    private TextView downloadText;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver downloadReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            if (id != downloadId) return;
            if (downloadDialog != null) downloadDialog.dismiss();
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            Uri uri = dm.getUriForDownloadedFile(id);
            if (uri == null) {
                Toast.makeText(MainActivity.this,
                        "Download finished. Open it from your notifications to install.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(uri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(install);
            } catch (Exception e) {
                Toast.makeText(MainActivity.this,
                        "Download finished. Open it from your notifications to install.",
                        Toast.LENGTH_LONG).show();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        webView = new WebView(this);
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, 6);
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(progressBar, barParams);
        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setUserAgentString(settings.getUserAgentString() + " INDUSStoreApp/1.0");
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                String host = url.getHost();
                // Store pages, sign-in and APK downloads stay inside the app.
                // Downloads must never escape to Chrome: the download listener
                // below handles them with in-app progress, like Play Store.
                String urlText = url.toString().toLowerCase();
                if (urlText.contains("action=download") || urlText.endsWith(".apk")
                        || (host != null && host.contains("backblazeb2"))) {
                    return false;
                }
                if (host != null && (host.equals(STORE_HOST)
                        || host.endsWith(".supabase.co")
                        || host.equals("accounts.google.com"))) {
                    return false;
                }
                // Everything else (official app pages, developer sites) opens in the browser.
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, url));
                } catch (Exception ignored) {
                }
                return true;
            }
        });

        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimeType, long contentLength) {
                String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
                if (!fileName.toLowerCase().endsWith(".apk")) fileName = fileName + ".apk";
                DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
                request.setTitle(fileName);
                request.setDescription("Downloading from INDUS APPS Store");
                request.setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS, fileName);
                request.setMimeType("application/vnd.android.package-archive");
                if (Build.VERSION.SDK_INT >= 26
                        && !getPackageManager().canRequestPackageInstalls()) {
                    Toast.makeText(MainActivity.this,
                            "Allow INDUS APPS to install apps, then tap Install again.",
                            Toast.LENGTH_LONG).show();
                    Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(settings);
                    return;
                }
                DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                downloadId = dm.enqueue(request);
                showDownloadProgress(fileName);
            }
        });

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(downloadReceiver,
                    new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                    Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(downloadReceiver,
                    new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
        }

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(STORE_URL);
        }
    }


    private void showDownloadProgress(String fileName) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);
        downloadText = new TextView(this);
        downloadText.setText("Starting download…");
        downloadBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        downloadBar.setMax(100);
        layout.addView(downloadText);
        layout.addView(downloadBar);
        downloadDialog = new AlertDialog.Builder(this)
                .setTitle("Downloading")
                .setView(layout)
                .setCancelable(false)
                .setNegativeButton("Cancel", (d, w) -> {
                    DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    if (downloadId != -1) dm.remove(downloadId);
                    downloadId = -1;
                })
                .create();
        downloadDialog.show();
        pollDownload();
    }

    private void pollDownload() {
        handler.postDelayed(() -> {
            if (downloadId == -1 || downloadDialog == null || !downloadDialog.isShowing()) return;
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            Cursor c = dm.query(new DownloadManager.Query().setFilterById(downloadId));
            if (c != null && c.moveToFirst()) {
                int status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                long done = c.getLong(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                long total = c.getLong(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    downloadText.setText("Download complete. Opening installer…");
                    downloadBar.setProgress(100);
                } else if (status == DownloadManager.STATUS_FAILED) {
                    downloadDialog.dismiss();
                    Toast.makeText(this, "Download failed. Check your internet and try again.",
                            Toast.LENGTH_LONG).show();
                } else {
                    if (total > 0) {
                        int pct = (int) (done * 100 / total);
                        downloadBar.setProgress(pct);
                        downloadText.setText(pct + "%  ·  "
                                + String.format("%.1f", done / 1048576.0) + " MB of "
                                + String.format("%.1f", total / 1048576.0) + " MB");
                    } else {
                        downloadText.setText(String.format("%.1f", done / 1048576.0)
                                + " MB downloaded…");
                    }
                    pollDownload();
                }
            }
            if (c != null) c.close();
        }, 500);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(downloadReceiver);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }
}
