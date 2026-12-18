package pl.mgrys.sigenpv;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Widzet ekranu glownego: biezace przeplywy energii (PV, dom, magazyn z SOC, siec) - odpowiednik schematu "Teraz".
 * Dane: GET {adres serwera}api/live (ten sam adres co w aplikacji). Odswiezanie: co ok. 1 min, tylko gdy telefon jest
 * wybudzony (alarm bez budzenia - nie zuzywa baterii przy wylaczonym ekranie), dotkniecie ikony odswiezania w rogu -
 * od razu, dotkniecie widzetu - otwiera aplikacje. Przy braku polaczenia pokazuje ostatnie dane jako nieaktualne.
 */
public class FlowWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "pl.mgrys.sigenpv.WIDGET_REFRESH";
    private static final String PREFS = "sigen", KEY_URL = "url", KEY_LAST = "widget_last", KEY_LAST_TS = "widget_last_ts";
    private static final long PERIOD_MS = 60_000;
    private static final int C_PV = 0xFFD95926, C_LOAD = 0xFF3987E5, C_BAT = 0xFF199E70, C_GRID = 0xFFC98500,
            C_ERR = 0xFFE66767, C_IDLE = 0x55888888;
    private static final float ACTIVE_KW = 0.03f;

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        schedule(ctx);
        refreshAsync(ctx);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle opts) {
        refreshAsync(ctx);          // zmiana rozmiaru - narysuj od nowa
    }

    @Override
    public void onEnabled(Context ctx) {
        schedule(ctx);
    }

    @Override
    public void onDisabled(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(refreshIntent(ctx));
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (ACTION_REFRESH.equals(intent.getAction())) {
            refreshAsync(ctx, goAsync());
            return;
        }
        super.onReceive(ctx, intent);
    }

    /** Odswiezenie wszystkich widzetow (np. po zmianie adresu serwera w aplikacji). */
    static void requestUpdate(Context ctx) {
        if (ids(ctx).length == 0) return;
        schedule(ctx);
        refreshAsync(ctx);
    }

    private static int[] ids(Context ctx) {
        return AppWidgetManager.getInstance(ctx).getAppWidgetIds(new ComponentName(ctx, FlowWidget.class));
    }

    private static PendingIntent refreshIntent(Context ctx) {
        Intent i = new Intent(ctx, FlowWidget.class).setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(ctx, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Alarm bez budzenia: dziala tylko gdy telefon nie spi (ekran wlaczony) - bez wplywu na baterie w nocy. */
    private static void schedule(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + PERIOD_MS, PERIOD_MS,
                refreshIntent(ctx));
    }

    private static void refreshAsync(Context ctx) {
        refreshAsync(ctx, null);
    }

    private static void refreshAsync(Context ctx, PendingResult pr) {
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                refresh(app);
            } catch (Throwable ignored) {
            } finally {
                if (pr != null) pr.finish();
            }
        }).start();
    }

    private static void refresh(Context ctx) {
        int[] ids = ids(ctx);
        if (ids.length == 0) return;
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String base = p.getString(KEY_URL, null);
        JSONObject d = null;
        String err = null;
        CloudRelay.Config cc = MainActivity.cloudConfig(p);         // 1.38: poza domem - przez chmure
        if (base == null && cc == null) {
            err = "Otwórz aplikację i podaj adres serwera";
        } else {
            try {
                d = new JSONObject(live(base, cc));
                if (!d.optBoolean("ok", false) && !d.has("inv_off")) err = "falownik nie odpowiada";
                if (err == null) p.edit().putString(KEY_LAST, d.toString()).putLong(KEY_LAST_TS, System.currentTimeMillis()).apply();
            } catch (Exception e) {
                err = "brak połączenia";
                d = null;
            }
        }
        boolean stale = false;
        if (d == null || err != null) {
            String last = p.getString(KEY_LAST, null);
            if (last != null) {
                try {
                    d = new JSONObject(last);
                    stale = true;
                } catch (Exception ignored) {
                    d = null;
                }
            }
        }
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        boolean dark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        float dens = ctx.getResources().getDisplayMetrics().density;
        for (int id : ids) {
            Bundle o = mgr.getAppWidgetOptions(id);
            int wdp = Math.max(180, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300));
            int hdp = Math.max(90, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140));
            float scale = Math.min(dens, 2.5f);                     // limit rozmiaru bitmapy (RemoteViews)
            Bitmap bmp = draw(Math.round(wdp * scale), Math.round(hdp * scale), scale, d, err, stale,
                    p.getLong(KEY_LAST_TS, 0), dark);
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_flow);
            rv.setImageViewBitmap(R.id.widget_img, bmp);
            Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            rv.setOnClickPendingIntent(R.id.widget_img, PendingIntent.getActivity(ctx, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            rv.setOnClickPendingIntent(R.id.widget_refresh, refreshIntent(ctx));
            mgr.updateAppWidget(id, rv);
        }
    }

    /** 1.38: /api/live z serwera w sieci domowej, a gdy nie odpowiada - przez chmure (jesli ustawiona). */
    private static String live(String base, CloudRelay.Config cc) throws Exception {
        Exception lanErr = null;
        if (base != null) {
            try {
                return get(base + "api/live");
            } catch (Exception e) {
                lanErr = e;
            }
        }
        if (cc == null) throw lanErr;
        CloudRelay.Response r = CloudRelay.get().request(cc, "GET", "/api/live", null, null, 15000);
        if (r.status != 200) throw new Exception("HTTP " + r.status);
        return new String(r.body, "UTF-8");
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Accept", "application/json");
        try (InputStream in = c.getInputStream()) {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    // ------------------------------------------------------------------ rysowanie
    static String kw(double v) {
        double a = Math.abs(v);
        return String.format(Locale.US, a < 10 ? "%.2f" : "%.1f", a).replace('.', ',') + " kW";
    }

    private static Bitmap draw(int w, int h, float s, JSONObject d, String err, boolean stale, long lastTs, boolean dark) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        int fg = dark ? 0xFFF0EFEC : 0xFF1F1E1D, muted = dark ? 0xFF9B9A94 : 0xFF6B6A65;
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(dark ? 0xEB1F1E1D : 0xF2FAF9F5);
        c.drawRoundRect(new RectF(0, 0, w, h), 18 * s, 18 * s, bg);

        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTextAlign(Paint.Align.CENTER);
        if (d == null) {
            t.setColor(fg);
            t.setTextSize(Math.min(15 * s, h * 0.12f));
            c.drawText("Sigen PV", w / 2f, h * 0.42f, t);
            t.setColor(C_ERR);
            t.setTextSize(Math.min(12 * s, h * 0.1f));
            c.drawText(err == null ? "brak danych" : err, w / 2f, h * 0.62f, t);
            return bmp;
        }
        double pv = Math.max(0, d.optDouble("pv", 0)), load = Math.max(0, d.optDouble("load", 0));
        double bat = d.optDouble("bat", 0), grid = d.optDouble("grid", 0);
        double soc = d.optDouble("soc", Double.NaN);
        boolean invOff = d.has("inv_off");

        // uklad jak schemat "Teraz": PV u gory, magazyn na dole, siec z lewej, dom z prawej, falownik w srodku
        float r = Math.min(h * 0.12f, w * 0.075f), pad = 6 * s;
        float cx = w / 2f, cy = h / 2f;
        float yPv = r + pad, yBat = h - r - pad, xGrid = Math.max(r + pad, w * 0.16f), xLoad = w - xGrid;
        line(c, cx, yPv, cx, cy, r, pv, true, C_PV, s);
        line(c, cx, yBat, cx, cy, r, bat, bat < 0, C_BAT, s);      // bat > 0 = ladowanie (do magazynu)
        line(c, xGrid, cy, cx, cy, r, grid, grid > 0, C_GRID, s);  // grid > 0 = pobor z sieci
        line(c, xLoad, cy, cx, cy, r, load, false, C_LOAD, s);
        Paint hub = new Paint(Paint.ANTI_ALIAS_FLAG);
        hub.setColor(invOff ? C_ERR : muted);
        c.drawCircle(cx, cy, r * 0.38f, hub);

        String bcap = (Double.isNaN(soc) ? "magazyn" : Math.round(soc) + " %")
                + (Math.abs(bat) < ACTIVE_KW ? "" : bat > 0 ? " · ładuje" : " · oddaje");
        String gcap = Math.abs(grid) < ACTIVE_KW ? "sieć" : grid > 0 ? "z sieci" : "do sieci";
        node(c, cx, yPv, r, C_PV, "☀", pv > ACTIVE_KW, kw(pv), "PV", fg, muted, h, -1, Double.NaN);
        node(c, cx, yBat, r, C_BAT, "🔋", Math.abs(bat) >= ACTIVE_KW, kw(bat), bcap, fg, muted, h, -1, soc);
        node(c, xGrid, cy, r, C_GRID, "⚡", Math.abs(grid) >= ACTIVE_KW, kw(grid), gcap, fg, muted, h, (xGrid + cx) / 2, Double.NaN);
        node(c, xLoad, cy, r, C_LOAD, "🏠", true, kw(load), "dom", fg, muted, h, (xLoad + cx) / 2, Double.NaN);

        // czas odczytu / stan (lewy gorny rog), odswiezanie (prawy gorny rog - tam jest pole dotyku)
        long ts = d.optLong("ts", 0) * 1000;
        if (ts <= 0) ts = lastTs;
        String when = ts > 0 ? new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(ts)) : "";
        t.setTextAlign(Paint.Align.LEFT);
        t.setTextSize(Math.min(11 * s, h * 0.085f));
        t.setColor(stale || invOff ? C_ERR : muted);
        c.drawText(when, pad + 4 * s, pad + t.getTextSize(), t);
        if (invOff || stale) {
            String st = invOff ? "falownik wyłączony" : (err == null ? "nieaktualne" : err);
            c.drawText(st, pad + 4 * s, pad + t.getTextSize() * 2.2f, t);
        }
        t.setTextAlign(Paint.Align.RIGHT);
        t.setColor(muted);
        t.setTextSize(Math.min(15 * s, h * 0.12f));
        c.drawText("↻", w - pad - 4 * s, pad + t.getTextSize(), t);
        return bmp;
    }

    private static void line(Canvas c, float x1, float y1, float x2, float y2, float r, double kwv, boolean toHub, int color, float s) {
        double a = Math.abs(kwv);
        boolean on = a >= ACTIVE_KW;
        float dx = x2 - x1, dy = y2 - y1, len = (float) Math.hypot(dx, dy);
        float ux = dx / len, uy = dy / len;
        float sx = x1 + ux * r * 1.05f, sy = y1 + uy * r * 1.05f, ex = x2 - ux * r * 0.5f, ey = y2 - uy * r * 0.5f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(on ? color : C_IDLE);
        p.setStrokeWidth(on ? (float) (2 * s + Math.min(1.0, a / 6.0) * 4 * s) : 1.5f * s);
        c.drawLine(sx, sy, ex, ey, p);
        if (!on) return;
        // strzalka w polowie linii
        float mx = (sx + ex) / 2, my = (sy + ey) / 2, k = toHub ? 1 : -1, ah = 5 * s + p.getStrokeWidth();
        float ax = ux * k, ay = uy * k;
        Path tri = new Path();
        tri.moveTo(mx + ax * ah, my + ay * ah);
        tri.lineTo(mx - ax * ah * 0.6f - ay * ah * 0.8f, my - ay * ah * 0.6f + ax * ah * 0.8f);
        tri.lineTo(mx - ax * ah * 0.6f + ay * ah * 0.8f, my - ay * ah * 0.6f - ax * ah * 0.8f);
        tri.close();
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setColor(color);
        c.drawPath(tri, f);
    }

    /** midX < 0: tekst z prawej strony wezla; midX >= 0: wartosc nad linia, podpis pod linia, wysrodkowane w midX.
     *  soc - poziom naladowania jako luk wokol wezla (NaN = bez). */
    private static void node(Canvas c, float x, float y, float r, int color, String icon, boolean on, String value, String cap,
                             int fg, int muted, int h, float midX, double soc) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(on ? (color & 0x00FFFFFF) | 0x40000000 : 0x22888888);
        c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.STROKE);
        float sw = Math.max(2f, r * 0.13f);
        p.setStrokeWidth(sw);
        p.setColor(on || !Double.isNaN(soc) ? (Double.isNaN(soc) ? color : C_IDLE) : C_IDLE);
        c.drawCircle(x, y, r, p);
        if (!Double.isNaN(soc)) {                     // poziom naladowania jako luk (od gory, zgodnie z zegarem)
            p.setColor(soc < 15 ? C_ERR : color);
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawArc(new RectF(x - r, y - r, x + r, y + r), -90, (float) (3.6 * Math.max(0, Math.min(100, soc))), false, p);
        }
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTextAlign(Paint.Align.CENTER);
        t.setTextSize(r * 0.95f);
        c.drawText(icon, x, y + r * 0.34f, t);
        float vs = Math.min(r * 0.9f, h * 0.115f), cs = Math.min(r * 0.68f, h * 0.085f);
        float tx, ty, ty2;
        if (midX < 0) {
            t.setTextAlign(Paint.Align.LEFT);
            tx = x + r + r * 0.45f;
            ty = y - (vs + cs * 1.15f) / 2 + vs * 0.85f;
            ty2 = ty + cs * 1.2f;
        } else {
            tx = midX;
            ty = y - vs * 0.45f;
            ty2 = y + cs * 1.35f;
        }
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(vs);
        t.setColor(on ? fg : muted);
        c.drawText(value, tx, ty, t);
        t.setTypeface(Typeface.DEFAULT);
        t.setTextSize(cs);
        t.setColor(muted);
        c.drawText(cap, tx, ty2, t);
    }
}
