package fr.nicolas.gpxwatch;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** The website gpx.studio, for drawing a route. What it would download goes to the watch instead. Needs internet. */
public class StudioActivity extends Activity {
    private static final String HOST = "gpx.studio";
    private static final int OPEN = 1, LOCATE = 2;
    private static final int LARGEST = 40 * 1000 * 1000;    // bytes

    private WebView web;
    private String script;
    private ValueCallback<Uri[]> chosen;            // waits for the files that the site opens
    private GeolocationPermissions.Callback locate; // waits for the permission
    private String locateOrigin;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(button(R.string.close, new View.OnClickListener() {
            @Override public void onClick(View v) {
                finish();
            }
        }), new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(button(R.string.send, new View.OnClickListener() {
            @Override public void onClick(View v) {
                web.evaluateJavascript("window.gpxwatch && gpxwatch.send()", null);
            }
        }), new LinearLayout.LayoutParams(0, -2, 2));
        page.addView(bar);
        web = new WebView(this);
        page.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        try {
            script = new String(Library.bytes(getAssets().open("studio.js")), "UTF-8");
        } catch (IOException e) {
            throw new IllegalStateException(e);     // part of the app itself
        }
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);               // the site keeps unfinished routes there
        s.setAllowFileAccess(false);
        web.addJavascriptInterface(new Bridge(), "gpxwatchApp");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
                inject(url);
            }

            @Override public void onPageFinished(WebView v, String url) {
                inject(url);
            }

            /** Other sites open in the browser, so that only gpx.studio can hand over files. */
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame() || ours(r.getUrl())) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                } catch (ActivityNotFoundException e) {
                    Log.w("gpxwatch", e);
                }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams p) {
                if (chosen != null) {
                    chosen.onReceiveValue(null);
                }
                chosen = callback;
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), OPEN);
                return true;
            }

            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (!ours(Uri.parse(origin))) {
                    callback.invoke(origin, false, false);
                } else if (located()) {
                    callback.invoke(origin, true, false);
                } else {
                    locate = callback;
                    locateOrigin = origin;
                    requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATE);
                }
            }
        });
        web.setDownloadListener(new DownloadListener() {
            @Override public void onDownloadStart(String url, String agent, String disposition, String type, long length) {
                if (url.matches("blob:https://gpx\\.studio/[0-9a-fA-F-]+")) {
                    web.evaluateJavascript("window.gpxwatch && gpxwatch.take('" + url + "')", null);
                }
            }
        });
        web.loadUrl("https://" + HOST + (Locale.getDefault().getLanguage().equals("fr") ? "/fr/app" : "/app"));
    }

    private static boolean ours(Uri u) {
        return "https".equals(u.getScheme()) && HOST.equals(u.getHost());
    }

    private void inject(String url) {
        if (url != null && ours(Uri.parse(url))) {
            web.evaluateJavascript(script, null);
        }
    }

    private boolean located() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** What the script on the page can call; not on the main thread. */
    private final class Bridge {
        @JavascriptInterface public void nothing() {
            say(R.string.draw, false);
        }

        @JavascriptInterface public void failed() {
            say(R.string.failed, false);
        }

        /** A GPX file, or a ZIP with several of them, as Base64. */
        @JavascriptInterface public void file(String text) {
            boolean ok = false;
            try {
                if (text.length() < LARGEST) {
                    for (Route r : routes(Base64.decode(text, Base64.DEFAULT))) {
                        Library.get(StudioActivity.this).add(r);
                        ok = true;
                    }
                }
            } catch (IOException e) {
                Log.w("gpxwatch", e);
            } catch (RuntimeException e) {          // whatever the page handed over
                Log.w("gpxwatch", e);
            }
            say(ok ? R.string.added : R.string.failed, ok);
        }
    }

    private List<Route> routes(byte[] b) throws IOException {
        List<Route> l = new ArrayList<Route>();
        MapShop shop = MapShop.get(this);
        if (b.length < 2 || b[0] != 'P' || b[1] != 'K') {
            l.add(Route.read(new ByteArrayInputStream(b), "gpx.studio", shop));
            return l;
        }
        ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(b));
        for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] part = new byte[8192];
            for (int n = z.read(part); n > 0; n = z.read(part)) {
                o.write(part, 0, n);
                if (o.size() > LARGEST) {
                    throw new IOException("too large");
                }
            }
            l.add(Route.read(new ByteArrayInputStream(o.toByteArray()), e.getName(), shop));
        }
        return l;
    }

    private void say(final int message, final boolean done) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                Toast.makeText(StudioActivity.this, message, Toast.LENGTH_LONG).show();
                if (done && !isDestroyed()) {
                    finish();                       // back to the list, where the route waits for the watch
                }
            }
        });
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request != OPEN || chosen == null) {
            return;
        }
        List<Uri> l = new ArrayList<Uri>();
        if (result == RESULT_OK && data != null && data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                l.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (result == RESULT_OK && data != null && data.getData() != null) {
            l.add(data.getData());
        }
        chosen.onReceiveValue(l.isEmpty() ? null : l.toArray(new Uri[0]));
        chosen = null;
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (request == LOCATE && locate != null) {
            locate.invoke(locateOrigin, located(), false);
            locate = null;
        }
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    private Button button(int label, View.OnClickListener action) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(getColor(R.color.accent));
        b.setOnClickListener(action);
        return b;
    }
}
