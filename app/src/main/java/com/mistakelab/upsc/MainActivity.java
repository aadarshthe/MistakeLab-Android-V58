package com.mistakelab.upsc;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.util.Locale;
import java.io.IOException;
import java.util.Collections;
import android.view.WindowInsets;
import android.graphics.Color;
import java.io.OutputStream;

public final class MainActivity extends Activity {
    private static final int PICK_FILES = 10, SAVE_FILE = 11;
    private static final String HOST = "appassets.androidplatform.net";
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private byte[] pendingSave;
    private boolean backPending;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.addView(web, new android.widget.FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return WindowInsets.CONSUMED;
            });
            root.requestApplyInsets();
        }
        web.setBackgroundColor(Color.WHITE);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.addJavascriptInterface(new SaveBridge(), "MistakeLabAndroid");
        web.addJavascriptInterface(new ReminderBridge(), "MistakeLabReminders");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String path = u.getPath();
                if ("https".equals(u.getScheme()) && path != null && path.startsWith("/assets/")
                        && !path.contains("..") && path.indexOf('\\') < 0) {
                    String file = path.substring(8);
                    String ext = file.substring(file.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
                    String type = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                    if (ext.equals("js")) type = "text/javascript";
                    if (ext.equals("css")) type = "text/css";
                    if (ext.equals("svg")) type = "image/svg+xml";
                    if (ext.equals("html")) type = "text/html";
                    if (type == null) type = "application/octet-stream";
                    try {
                        return new WebResourceResponse(type, type.startsWith("text/") ? "utf-8" : null,
                            200, "OK", Collections.singletonMap("Cache-Control","no-cache"), getAssets().open(file));
                    } catch (IOException ignored) {}
                }
                return new WebResourceResponse("text/plain","UTF-8",404,"Missing",null,null);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("https".equals(uri.getScheme()) && HOST.equals(uri.getHost())) return false;
                if ("https".equals(uri.getScheme()) || "mailto".equals(uri.getScheme())) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
                    catch (ActivityNotFoundException e) { Toast.makeText(MainActivity.this, "No app can open this link", Toast.LENGTH_LONG).show(); }
                }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try { startActivityForResult(params.createIntent(), PICK_FILES); }
                catch (ActivityNotFoundException e) { fileCallback = null; callback.onReceiveValue(null); Toast.makeText(MainActivity.this, "No file picker found", Toast.LENGTH_LONG).show(); }
                return true;
            }
        });
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
        if (state == null || web.restoreState(state) == null) web.loadUrl("https://" + HOST + "/assets/index.html");
    }

    final class ReminderBridge {
        @JavascriptInterface public String settings() { return ReminderReceiver.settings(MainActivity.this); }
        @JavascriptInterface public void configure(String slot, boolean enabled, int hour, int minute) {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !("morning".equals(slot) || "evening".equals(slot)) || hour < 0 || hour > 23 || minute < 0 || minute > 59) return;
                ReminderReceiver.configure(MainActivity.this, slot, enabled, hour, minute);
                if (enabled && android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 33);
            });
        }
    }
    final class SaveBridge {
        @JavascriptInterface public void save(String name, String mime, String encoded) {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (pendingSave != null) { Toast.makeText(MainActivity.this, "Finish the previous save first", Toast.LENGTH_LONG).show(); return; }
                try {
                    if (encoded == null || encoded.length() > 20 * 1024 * 1024 + 8)
                        throw new IllegalArgumentException("File too large");
                    pendingSave = Base64.decode(encoded, Base64.DEFAULT);
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType(mime == null || mime.isEmpty() ? "application/octet-stream" : mime);
                    intent.putExtra(Intent.EXTRA_TITLE, name == null || name.isEmpty() ? "mistakelab-download" : name);
                    startActivityForResult(intent, SAVE_FILE);
                } catch (RuntimeException e) { pendingSave = null; Toast.makeText(MainActivity.this, "Could not open the save dialog", Toast.LENGTH_LONG).show(); }
            });
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_FILES && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            fileCallback = null;
        } else if (request == SAVE_FILE) {
            byte[] bytes = pendingSave;
            pendingSave = null;
            if (result == RESULT_OK && data != null && data.getData() != null && bytes != null) {
                final Uri destination = data.getData();
                final android.content.Context context = getApplicationContext();
                new Thread(() -> {
                    boolean saved = false;
                    try (OutputStream output = context.getContentResolver().openOutputStream(destination)) {
                        if (output == null) throw new IOException("No output stream");
                        output.write(bytes);
                        output.flush();
                        saved = true;
                    } catch (Exception ignored) { saved = false; }
                    final boolean success = saved;
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                        Toast.makeText(context, success ? "File saved" : "Could not save the file", Toast.LENGTH_LONG).show());
                }, "MistakeLab-export").start();
            }
        }
    }
    @Override protected void onSaveInstanceState(Bundle state) { super.onSaveInstanceState(state); web.saveState(state); }
    @Override public void onBackPressed() {
        if (backPending || isFinishing() || isDestroyed()) return;
        backPending = true;
        web.evaluateJavascript("Boolean(window.mlBack && window.mlBack())", handled -> {
            backPending = false;
            if (!isFinishing() && !isDestroyed() && !"true".equals(handled)) moveTaskToBack(true);
        });
    }
}
