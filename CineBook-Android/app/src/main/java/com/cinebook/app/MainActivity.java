package com.cinebook.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * CineBook app: a full-screen WebView around the CineBook website.
 * By default the website files inside app/src/main/assets are used (works as an app of its own).
 * To always show your hosted site instead, put its address in SITE_URL.
 */
public class MainActivity extends Activity {

    /** Leave empty to run from the files inside the app. Or use your hosted address, e.g. "https://your-site.netlify.app/" */
    private static final String SITE_URL = "";

    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private static final int REQ_FILE = 11;
    private static final int REQ_CAMERA = 12;
    private static final int REQ_NOTIFY = 13;
    private static final long MAX_SAVE_BYTES = 15L * 1024 * 1024;

    private WebView web;
    private FrameLayout root;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private ValueCallback<Uri[]> filePicker;
    private PermissionRequest pendingCamera;
    private long lastBack = 0;
    private String siteHost = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        root = new FrameLayout(this);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        if (SITE_URL.length() > 0) {
            Uri u = Uri.parse(SITE_URL);
            siteHost = u.getHost() == null ? "" : u.getHost();
        }

        boolean debuggable = (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        WebView.setWebContentsDebuggingEnabled(debuggable);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setTextZoom(100);
        s.setSafeBrowsingEnabled(true);
        s.setUserAgentString(s.getUserAgentString() + " CineBookApp/1.0");

        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new AppClient());
        web.setWebChromeClient(new AppChrome());

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(SITE_URL.length() > 0 ? SITE_URL : "https://" + ASSET_HOST + "/index.html");
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            root.removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }

    private boolean isOurHost(String h) {
        return h != null && (h.equals(ASSET_HOST) || (siteHost.length() > 0 && h.equals(siteHost)));
    }

    // ------------------------------------------------------------------ back button
    @Override
    public void onBackPressed() {
        if (customView != null) {
            hideCustomView();
            return;
        }
        web.evaluateJavascript(
                "(function(){try{return window.appBack?window.appBack():false}catch(e){return false}})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String v) {
                        if ("true".equals(v)) return;
                        long now = System.currentTimeMillis();
                        if (now - lastBack < 2000) {
                            finish();
                        } else {
                            lastBack = now;
                            Toast.makeText(MainActivity.this, "Press back again to exit", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
    }

    // ------------------------------------------------------------------ pages and links
    private class AppClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
            Uri u = req.getUrl();
            if (!ASSET_HOST.equals(u.getHost()) || SITE_URL.length() > 0) return null;
            if (!"GET".equalsIgnoreCase(req.getMethod())) return null;
            String p = u.getPath();
            if (p == null || p.equals("/") || p.length() == 0) p = "/index.html";
            p = p.substring(1);
            if (p.contains("..")) return notFound();
            try {
                InputStream in = getAssets().open(p);
                Map<String, String> h = new HashMap<String, String>();
                h.put("Cache-Control", "no-cache");
                return new WebResourceResponse(mime(p), isText(p) ? "utf-8" : null, 200, "OK", h, in);
            } catch (IOException e) {
                return notFound();
            }
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
            Uri u = req.getUrl();
            if (isOurHost(u.getHost())) return false;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(MainActivity.this, "No app can open this link", Toast.LENGTH_SHORT).show();
            }
            return true;
        }
    }

    private WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
    }

    private static boolean isText(String p) {
        String x = p.toLowerCase(Locale.ROOT);
        return x.endsWith(".html") || x.endsWith(".js") || x.endsWith(".css") || x.endsWith(".json") || x.endsWith(".svg") || x.endsWith(".txt");
    }

    private static String mime(String p) {
        String x = p.toLowerCase(Locale.ROOT);
        if (x.endsWith(".html")) return "text/html";
        if (x.endsWith(".js")) return "application/javascript";
        if (x.endsWith(".css")) return "text/css";
        if (x.endsWith(".json")) return "application/json";
        if (x.endsWith(".svg")) return "image/svg+xml";
        if (x.endsWith(".png")) return "image/png";
        if (x.endsWith(".jpg") || x.endsWith(".jpeg")) return "image/jpeg";
        if (x.endsWith(".webp")) return "image/webp";
        if (x.endsWith(".woff2")) return "font/woff2";
        if (x.endsWith(".pdf")) return "application/pdf";
        return "application/octet-stream";
    }

    // ------------------------------------------------------------------ camera, file picker, full-screen video
    private class AppChrome extends WebChromeClient {
        @Override
        public void onPermissionRequest(final PermissionRequest request) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    boolean ours = isOurHost(request.getOrigin().getHost());
                    boolean wantsCamera = false;
                    for (String r : request.getResources()) {
                        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) wantsCamera = true;
                    }
                    if (!ours || !wantsCamera) {
                        request.deny();
                        return;
                    }
                    if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
                    } else {
                        pendingCamera = request;
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
                    }
                }
            });
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
            if (filePicker != null) filePicker.onReceiveValue(null);
            filePicker = cb;
            try {
                startActivityForResult(params.createIntent(), REQ_FILE);
            } catch (ActivityNotFoundException e) {
                filePicker = null;
                return false;
            }
            return true;
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            if (customView != null) {
                callback.onCustomViewHidden();
                return;
            }
            customView = view;
            customCallback = callback;
            web.setVisibility(View.GONE);
            root.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }

        @Override
        public void onHideCustomView() {
            hideCustomView();
        }
    }

    private void hideCustomView() {
        if (customView == null) return;
        root.removeView(customView);
        customView = null;
        web.setVisibility(View.VISIBLE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && filePicker != null) {
            filePicker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            filePicker = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFY && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            sendToken();
        }
        if (requestCode == REQ_CAMERA && pendingCamera != null) {
            boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (ok) pendingCamera.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
            else pendingCamera.deny();
            pendingCamera = null;
        }
    }

    // ------------------------------------------------------------------ saving files (PDF ticket, invoice, calendar...)
    /** The website calls Android.save(fileName, mimeType, base64) for downloads. */
    class Bridge {
        /** The page calls this once it is ready: asks permission, then hands back the phone's push token. */
        @JavascriptInterface
        public void requestPush() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (android.os.Build.VERSION.SDK_INT >= 33
                            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
                    } else {
                        sendToken();
                    }
                }
            });
        }

        @JavascriptInterface
        public void save(String name, String mimeType, String base64) {
            try {
                String clean = (name == null ? "file" : name).replaceAll("[^A-Za-z0-9._-]", "_");
                if (clean.length() > 80) clean = clean.substring(clean.length() - 80);
                String ext = clean.contains(".") ? clean.substring(clean.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
                String type;
                if (ext.equals("pdf")) type = "application/pdf";
                else if (ext.equals("ics")) type = "text/calendar";
                else if (ext.equals("csv")) type = "text/csv";
                else if (ext.equals("png")) type = "image/png";
                else if (ext.equals("jpg") || ext.equals("jpeg")) type = "image/jpeg";
                else {
                    toast("This file type cannot be saved");
                    return;
                }
                if (base64 == null || base64.length() > MAX_SAVE_BYTES * 4 / 3) {
                    toast("File is too large");
                    return;
                }
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);

                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, clean);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, type);
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/CineBook");
                cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
                final Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) {
                    toast("Could not save the file");
                    return;
                }
                OutputStream out = getContentResolver().openOutputStream(uri);
                if (out == null) {
                    toast("Could not save the file");
                    return;
                }
                try {
                    out.write(bytes);
                } finally {
                    out.close();
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(uri, done, null, null);

                final String openType = type;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(MainActivity.this, "Saved in Downloads/CineBook", Toast.LENGTH_SHORT).show();
                        try {
                            Intent i = new Intent(Intent.ACTION_VIEW);
                            i.setDataAndType(uri, openType);
                            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(i);
                        } catch (Exception ignored) {
                            // No app to open it: the file is still saved.
                        }
                    }
                });
            } catch (Exception e) {
                toast("Could not save the file");
            }
        }
    }

    private void sendToken() {
        com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || web == null) return;
            String t = task.getResult();
            web.evaluateJavascript("window.onFcmToken&&window.onFcmToken(" + org.json.JSONObject.quote(t) + ")", null);
        });
    }

    private void toast(final String t) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(MainActivity.this, t, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
