package es.yer.llamadas;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

/** Pantalla de la app: HTML local (assets/index.html) con un puente a Android. */
public class MainActivity extends Activity {
    static final int RC_ROLE = 10, RC_PERM = 11;
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0A0A0C);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(), "App");
        web.setWebViewClient(new WebViewClient());
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (web != null) web.evaluateJavascript("window.refresh && refresh()", null);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        refresh();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        refresh();
    }

    private RoleManager roles() {
        return getSystemService(RoleManager.class);
    }

    private boolean roleAvailable() {
        RoleManager rm = roles();
        return rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING);
    }

    private boolean hasRole() {
        RoleManager rm = roles();
        return roleAvailable() && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
    }

    private boolean granted(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void safeStart(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
    }

    class Bridge {
        @JavascriptInterface
        public String status() {
            try {
                SharedPreferences p = Store.prefs(MainActivity.this);
                JSONObject o = new JSONObject();
                o.put("role", hasRole());
                o.put("roleAvailable", roleAvailable());
                o.put("contacts", granted(Manifest.permission.READ_CONTACTS));
                o.put("notif", Build.VERSION.SDK_INT < 33 || granted("android.permission.POST_NOTIFICATIONS"));
                o.put("enabled", p.getBoolean("enabled", true));
                o.put("hidden", p.getBoolean("hidden", true));
                o.put("insist", p.getBoolean("insist", true));
                o.put("aiNumber", p.getString("aiNumber", ""));
                o.put("log", Store.log(MainActivity.this));
                o.put("brand", Build.MANUFACTURER);
                o.put("sdk", Build.VERSION.SDK_INT);
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public void setFlag(String key, boolean value) {
            if ("enabled".equals(key) || "hidden".equals(key) || "insist".equals(key)) {
                Store.prefs(MainActivity.this).edit().putBoolean(key, value).apply();
            }
        }

        @JavascriptInterface
        public void setAiNumber(String number) {
            Store.prefs(MainActivity.this).edit().putString("aiNumber", number == null ? "" : number.trim()).apply();
        }

        @JavascriptInterface
        public void requestRole() {
            runOnUiThread(() -> {
                RoleManager rm = roles();
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), RC_ROLE);
                } else {
                    safeStart(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
                }
            });
        }

        @JavascriptInterface
        public void requestContacts() {
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, RC_PERM));
        }

        @JavascriptInterface
        public void requestNotif() {
            if (Build.VERSION.SDK_INT >= 33) {
                runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, RC_PERM));
            }
        }

        @JavascriptInterface
        public void dial(String code) {
            runOnUiThread(() -> safeStart(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(code)))));
        }

        @JavascriptInterface
        public void openDefaultApps() {
            runOnUiThread(() -> safeStart(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)));
        }

        @JavascriptInterface
        public void openAppSettings() {
            runOnUiThread(() -> safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        }

        @JavascriptInterface
        public void clearLog() {
            Store.clear(MainActivity.this);
        }
    }
}
