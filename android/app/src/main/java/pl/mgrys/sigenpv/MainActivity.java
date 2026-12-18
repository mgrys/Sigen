package pl.mgrys.sigenpv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Html;
import android.text.InputType;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sigen PV Monitor / Sigen Dashboard na telefonie: okno z dashboardem dzialajacym na komputerze w sieci domowej.
 * Adres serwera (np. http://192.168.0.50:8000) podaje sie przy pierwszym uruchomieniu; zmiana: przycisk
 * "Adres serwera" w stopce dashboardu albo na stronie bledu polaczenia.
 *
 * Brak polaczenia (np. restart aplikacji na komputerze) -> strona bledu z przyciskami i ponawianiem co 10 s,
 * nigdy pusty (czarny) ekran. Po powrocie do aplikacji po ponad 3 min w tle dashboard jest przeladowywany
 * (wczesniej 10 min - telefon pokazywal stare dane), a przy krotszej przerwie strona sama odswieza dane.
 *
 * 1.38: zdalnie przez chmure MQTT (Ustawienia: "Chmura…" w oknie adresu). Gdy serwer w sieci domowej / VPN nie
 * odpowiada, strona laduje sie z https://chmura.sigen/ - kazde zapytanie idzie przez brokera (CloudRelay) do
 * przekaznika cloud_relay.py na serwerze. Przez chmure tylko podglad (zmiany - w sieci domowej).
 */
public class MainActivity extends Activity {
    private static final String PREFS = "sigen", KEY_URL = "url";
    static final String CLOUD_HOST = "chmura.sigen", CLOUD_ORIGIN = "https://chmura.sigen/";
    static final String K_CH = "cloud_host", K_CP = "cloud_port", K_CU = "cloud_user", K_CK = "cloud_pass", K_CT = "cloud_topic";
    private static final long RETRY_MS = 10_000, STALE_MS = 3 * 60_000;   // po > 3 min w tle - przeladowanie
    private FrameLayout root;
    private WebView web;
    private SharedPreferences prefs;
    private AlertDialog dialog;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean errorPage;          // wyswietlana strona bledu (ponawianie)
    private boolean loadedOk;           // dashboard zaladowany
    private long pausedAt;
    private volatile boolean viaCloud;  // 1.38: strona ladowana przez chmure
    private volatile String userAgent = "";
    private volatile String relayError;
    private final Runnable retry = () -> {
        if (errorPage && !isFinishing()) loadDashboard();
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(31, 30, 29));
        setContentView(root);
        CookieManager.getInstance().setAcceptCookie(true);   // sesja po wpisaniu PIN-u
        createWebView();
        if (prefs.getString(KEY_URL, null) == null) {
            askAddress(false);
        } else {
            loadDashboard();
        }
    }

    private void createWebView() {
        if (web != null) {
            root.removeView(web);
            web.destroy();
        }
        web = new WebView(this);
        web.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        web.setBackgroundColor(Color.rgb(31, 30, 29));
        root.addView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // dashboard pamieta ukryte serie wykresow itp. (localStorage)
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);   // zawsze aktualna strona po aktualizacji aplikacji na komputerze
        s.setUserAgentString(s.getUserAgentString() + " SigenApp/" + BuildConfigCompat.versionName(this));
        userAgent = s.getUserAgentString();
        web.addJavascriptInterface(new Bridge(), "SigenApp");
        web.setWebChromeClient(new WebChromeClient());       // okna potwierdzen (confirm/alert) ze strony
        web.setWebViewClient(new Client());
    }

    private void loadDashboard() {
        ui.removeCallbacks(retry);
        String url = prefs.getString(KEY_URL, null);
        CloudRelay.Config cc = cloudConfig(prefs);
        if (url == null && cc == null) {
            askAddress(false);
            return;
        }
        errorPage = false;
        loadedOk = false;
        if (cc == null) {
            viaCloud = false;
            web.loadUrl(url);
            return;
        }
        // 1.38: najpierw serwer w sieci domowej / VPN (2,5 s), inaczej przez chmure
        new Thread(() -> {
            boolean lan = url != null && reachable(url + "api/live", 2500);
            ui.post(() -> {
                if (isFinishing()) return;
                viaCloud = !lan;
                web.loadUrl(lan ? url : CLOUD_ORIGIN);
            });
        }, "sigen-probe").start();
    }

    /** 1.38: ustawienia chmury z pamieci telefonu albo null (wylaczone). */
    static CloudRelay.Config cloudConfig(SharedPreferences p) {
        CloudRelay.Config c = new CloudRelay.Config();
        c.host = p.getString(K_CH, "").trim();
        c.topic = p.getString(K_CT, "").trim();
        c.user = p.getString(K_CU, "").trim();
        c.pass = p.getString(K_CK, "");
        c.port = p.getInt(K_CP, 8883);
        c.tls = c.port != 1883;
        return c.valid() ? c : null;
    }

    private static boolean reachable(String url, int ms) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(ms);
            c.setReadTimeout(ms);
            return c.getResponseCode() > 0;
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        FlowWidget.requestUpdate(this);     // po wyjsciu z aplikacji widzet pokazuje swiezy stan
        pausedAt = SystemClock.elapsedRealtime();
        CookieManager.getInstance().flush();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        boolean stale = pausedAt > 0 && SystemClock.elapsedRealtime() - pausedAt > STALE_MS;
        String cur = web.getUrl();
        boolean blank = cur == null || cur.startsWith("about:") || cur.startsWith("data:");
        if ((prefs.getString(KEY_URL, null) != null || cloudConfig(prefs) != null) && (errorPage || stale || (blank && !loadedOk))
                && (dialog == null || !dialog.isShowing())) {
            loadDashboard();
        }
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(retry);
        if (web != null) web.destroy();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (!errorPage && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    /** Normalizacja adresu: "192.168.0.50" -> "http://192.168.0.50:8000/". */
    static String normalize(String in) {
        String u = in == null ? "" : in.trim();
        if (u.isEmpty()) return null;
        if (!u.matches("(?i)^https?://.*")) u = "http://" + u;
        Uri p = Uri.parse(u);
        if (p.getHost() == null || p.getHost().isEmpty()) return null;
        if (p.getPort() == -1 && "http".equalsIgnoreCase(p.getScheme())) {
            u = p.getScheme() + "://" + p.getHost() + ":8000" + (p.getPath() == null ? "" : p.getPath());
        }
        String path = Uri.parse(u).getPath();
        if (path == null || path.isEmpty()) u += "/";
        return u;
    }

    private void askAddress(boolean cancelable) {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        TextView info = new TextView(this);
        info.setText(R.string.address_info);
        EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        in.setSingleLine(true);
        in.setText(prefs.getString(KEY_URL, "http://192.168.0."));
        in.setSelection(in.getText().length());
        box.addView(info);
        box.addView(in);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(R.string.address_title)
                .setView(box)
                .setCancelable(cancelable)
                .setPositiveButton(R.string.connect, null);
        if (cancelable) b.setNegativeButton(R.string.cancel, null);
        else b.setNegativeButton(R.string.close_app, (d, w) -> finish());
        b.setNeutralButton("Chmura…", (d, w) -> ui.post(this::askCloud));
        dialog = b.create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String url = normalize(in.getText().toString());
            if (url == null) {
                in.setError(getString(R.string.bad_address));
                return;
            }
            prefs.edit().putString(KEY_URL, url).apply();
            FlowWidget.requestUpdate(MainActivity.this);     // widzet od razu z nowego adresu
            dialog.dismiss();
            web.clearHistory();
            loadDashboard();
        }));
        dialog.show();
    }

    /** 1.38: ustawienia zdalnego dostepu przez chmure MQTT (z chmura.ini na serwerze). */
    private void askCloud() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        TextView info = new TextView(this);
        info.setText("Dostęp spoza domu bez VPN – przez broker MQTT (np. EMQX). Wpisz to samo co w pliku chmura.ini "
                + "na serwerze. Hasło zostaje tylko w tym telefonie. Pusty adres = chmura wyłączona.");
        EditText host = field(box, "adres brokera (host[:port])", InputType.TYPE_TEXT_VARIATION_URI);
        EditText user = field(box, "użytkownik", InputType.TYPE_TEXT_VARIATION_NORMAL);
        EditText pass = field(box, "hasło", InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText topic = field(box, "temat (np. sigen/7b2c…)", InputType.TYPE_TEXT_VARIATION_NORMAL);
        box.addView(info, 0);
        int port = prefs.getInt(K_CP, 8883);
        String h = prefs.getString(K_CH, "");
        host.setText(h.isEmpty() ? "" : (port == 8883 ? h : h + ":" + port));
        user.setText(prefs.getString(K_CU, ""));
        pass.setText(prefs.getString(K_CK, ""));
        topic.setText(prefs.getString(K_CT, ""));
        dialog = new AlertDialog.Builder(this)
                .setTitle("Chmura (poza domem)")
                .setView(box)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("Zapisz", (d, w) -> {
                    String hv = host.getText().toString().trim();
                    int pv = 8883;
                    int i = hv.lastIndexOf(':');
                    if (i > 0) {
                        try {
                            pv = Integer.parseInt(hv.substring(i + 1));
                            hv = hv.substring(0, i);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    prefs.edit().putString(K_CH, hv).putInt(K_CP, pv)
                            .putString(K_CU, user.getText().toString().trim())
                            .putString(K_CK, pass.getText().toString())
                            .putString(K_CT, topic.getText().toString().trim().replaceAll("^/+|/+$", "")).apply();
                    CloudRelay.get().close();
                    FlowWidget.requestUpdate(MainActivity.this);
                    loadDashboard();
                })
                .create();
        dialog.show();
    }

    private EditText field(LinearLayout box, String hint, int variation) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT | variation);
        box.addView(e);
        return e;
    }

    /** 1.38: zapytanie strony przez chmure -> odpowiedz dla WebView (watek WebView, nie UI). */
    private WebResourceResponse relay(WebResourceRequest req) {
        String m = req.getMethod() == null ? "GET" : req.getMethod().toUpperCase();
        if (!m.equals("GET") && !m.equals("HEAD")) {
            return text(403, "application/json", "{\"ok\":false,\"error\":\"przez chmurę tylko podgląd – zmiany w sieci domowej\"}");
        }
        Uri u = req.getUrl();
        String path = (u.getEncodedPath() == null || u.getEncodedPath().isEmpty() ? "/" : u.getEncodedPath())
                + (u.getEncodedQuery() != null ? "?" + u.getEncodedQuery() : "");
        Map<String, String> h = new HashMap<>();
        for (Map.Entry<String, String> e : req.getRequestHeaders().entrySet()) {
            String k = e.getKey().toLowerCase();
            if (k.equals("accept") || k.equals("content-type")) h.put(k, e.getValue());
        }
        h.put("user-agent", userAgent);
        String ck = CookieManager.getInstance().getCookie(CLOUD_ORIGIN);
        if (ck != null) h.put("cookie", ck);
        try {
            CloudRelay.Response r = CloudRelay.get().request(cloudConfig(prefs), m, path, h, null, 25000);
            List<String> sc = r.headers.get("set-cookie");
            if (sc != null) for (String c : sc) CookieManager.getInstance().setCookie(CLOUD_ORIGIN, c);
            String ct = r.header("content-type");
            String mime = "application/octet-stream", enc = null;
            if (ct != null) {
                String[] parts = ct.split(";");
                mime = parts[0].trim();
                for (String x : parts) {
                    String t = x.trim().toLowerCase();
                    if (t.startsWith("charset=")) enc = t.substring(8);
                }
            }
            int st = r.status;
            if (st >= 300 && st < 400) st = 502;           // WebView nie przyjmuje przekierowan z tego miejsca
            Map<String, String> rh = new HashMap<>();
            rh.put("Cache-Control", "no-store");
            relayError = null;
            return new WebResourceResponse(mime, enc, st, st < 400 ? "OK" : "Error", rh, new ByteArrayInputStream(r.body));
        } catch (Exception e) {
            relayError = e.getMessage() != null ? e.getMessage() : e.toString();
            return text(504, "text/plain", relayError);
        }
    }

    private static WebResourceResponse text(int status, String mime, String body) {
        Map<String, String> rh = new HashMap<>();
        rh.put("Cache-Control", "no-store");
        return new WebResourceResponse(mime, "utf-8", status, status < 400 ? "OK" : "Error", rh,
                new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }

    /** Strona bledu w oknie (zamiast pustego ekranu) + ponawianie co RETRY_MS. */
    private void showError(String what) {
        if (isFinishing()) return;
        errorPage = true;
        loadedOk = false;
        String url = Html.escapeHtml(viaCloud ? "chmura (" + prefs.getString(K_CH, "?") + ")" : prefs.getString(KEY_URL, "?"));
        if (viaCloud && relayError != null) what = relayError;
        String html = "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{margin:0;padding:28px 22px;font:16px/1.45 system-ui,sans-serif;background:#1f1e1d;color:#f0efec}"
                + "h1{font-size:20px;margin:0 0 12px}p{color:#c3c2b7}.u{color:#f0efec;word-break:break-all}"
                + "button{font:inherit;padding:11px 16px;margin:14px 10px 0 0;border-radius:10px;border:1px solid #555;"
                + "background:#2a2927;color:#f0efec}.p{background:#2a78d6;border-color:#2a78d6}"
                + "small{display:block;margin-top:22px;color:#8d8c86}</style></head><body>"
                + "<h1>" + Html.escapeHtml(getString(R.string.no_connection)) + "</h1>"
                + "<p>Adres: <span class='u'>" + url + "</span><br>Błąd: " + Html.escapeHtml(what) + "</p>"
                + (viaCloud ? "<p>Połączenie przez chmurę: sprawdź internet w telefonie oraz czy serwer w domu działa "
                + "i ma połączenie z brokerem (chmura.ini). Ustawienia chmury: Zmień adres → Chmura…</p>"
                : "<p>Sprawdź, czy komputer z aplikacją jest włączony i czy telefon jest w tej samej sieci Wi-Fi. "
                + "Po restarcie aplikacji na komputerze połączenie wróci samo.</p>")
                + "<button class='p' onclick='SigenApp.retry()'>" + Html.escapeHtml(getString(R.string.retry)) + "</button>"
                + "<button onclick='SigenApp.changeAddress()'>" + Html.escapeHtml(getString(R.string.change_address)) + "</button>"
                + "<small>Ponawiam automatycznie co 10 s…</small></body></html>";
        web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
        ui.removeCallbacks(retry);
        ui.postDelayed(retry, RETRY_MS);
    }

    private boolean sameServer(Uri u) {
        if (CLOUD_HOST.equalsIgnoreCase(u.getHost())) return true;
        Uri base = Uri.parse(prefs.getString(KEY_URL, ""));
        return u.getHost() != null && u.getHost().equalsIgnoreCase(base.getHost()) && u.getPort() == base.getPort();
    }

    private class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
            Uri u = req.getUrl();
            if (("http".equals(u.getScheme()) || "https".equals(u.getScheme())) && sameServer(u)) return false;
            try {   // linki zewnetrzne (GitHub, mailto: itp.) w przegladarce / poczcie
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            } catch (ActivityNotFoundException ignored) {
            }
            return true;
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
            if (req.getUrl() != null && CLOUD_HOST.equalsIgnoreCase(req.getUrl().getHost())) return relay(req);
            return null;
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (!errorPage && url != null && url.startsWith("http")) loadedOk = true;
            if (!errorPage && url != null && url.startsWith(CLOUD_ORIGIN)) {       // 1.38: znaczek "przez chmure"
                view.evaluateJavascript("(function(){if(document.getElementById('sg-cloud'))return;var b=document.createElement('div');"
                        + "b.id='sg-cloud';b.textContent='\u2601 przez chmurę';b.style.cssText='position:fixed;right:8px;bottom:8px;z-index:99999;"
                        + "font:12px system-ui,sans-serif;padding:3px 8px;border-radius:10px;background:rgba(42,120,214,.85);color:#fff;"
                        + "pointer-events:none';document.body.appendChild(b);})()", null);
            }
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
            if (req.isForMainFrame()) showError(String.valueOf(err.getDescription()));
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest req, WebResourceResponse resp) {
            if (req.isForMainFrame() && resp.getStatusCode() >= 500) showError("HTTP " + resp.getStatusCode());
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            // proces strony padl (np. brak pamieci) - nowe okno zamiast zamkniecia aplikacji / czarnego ekranu
            ui.post(() -> {
                createWebView();
                loadDashboard();
            });
            return true;
        }
    }

    /** Dostepne ze strony jako window.SigenApp (przycisk "Adres serwera" w stopce dashboardu). */
    private class Bridge {
        @JavascriptInterface
        public void changeAddress() {
            runOnUiThread(() -> askAddress(true));
        }

        @JavascriptInterface
        public void retry() {
            runOnUiThread(MainActivity.this::loadDashboard);
        }

        @JavascriptInterface
        public String version() {
            return BuildConfigCompat.versionName(MainActivity.this);
        }
    }
}
