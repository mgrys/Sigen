package pl.mgrys.sigenpv;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

/**
 * 1.38: zdalny dostep przez chmure MQTT (bez tunelu / VPN) - klient przekaznika cloud_relay.py na serwerze.
 * Zapytanie HTTP -> wiadomosc na <temat>/req/<klient>, odpowiedz (w czesciach) z <temat>/res/<klient>.
 * Czysta Java (bez Androida) - jeden obiekt na proces, watkobezpieczny.
 */
final class CloudRelay implements MqttLite.Listener {
    static final class Config {
        String host, user, pass, topic;
        int port = 8883;
        boolean tls = true;

        boolean valid() {
            return host != null && !host.isEmpty() && topic != null && !topic.isEmpty();
        }

        String key() {
            return host + ":" + port + "|" + user + "|" + pass + "|" + topic + "|" + tls;
        }
    }

    static final class Response {
        int status;
        Map<String, List<String>> headers = new HashMap<>();
        byte[] body = new byte[0];

        String header(String k) {
            List<String> v = headers.get(k);
            return v == null || v.isEmpty() ? null : v.get(0);
        }
    }

    private static final class Pending {
        final CountDownLatch done = new CountDownLatch(1);
        final Map<Integer, byte[]> parts = new HashMap<>();
        Map<String, Object> head;
        int of = -1;
    }

    private static CloudRelay inst;
    private final SecureRandom rnd = new SecureRandom();
    private final String me = "app" + hex(5);
    private final Map<String, Pending> pending = new ConcurrentHashMap<>();
    private MqttLite mqtt;
    private Config cfg;
    private String cfgKey;
    private volatile String serverStatus;     // ostatni <temat>/status (retained) - JSON z online / ver
    private volatile String lastError;

    static synchronized CloudRelay get() {
        if (inst == null) inst = new CloudRelay();
        return inst;
    }

    String serverStatus() {
        return serverStatus;
    }

    String lastError() {
        return lastError;
    }

    /** Polaczenie (albo ponowne po zmianie ustawien / zerwaniu). */
    synchronized void ensure(Config c, int timeoutMs) throws IOException {
        if (c == null || !c.valid()) throw new IOException("brak ustawień chmury");
        if (mqtt != null && mqtt.isConnected() && c.key().equals(cfgKey)) return;
        if (mqtt != null) mqtt.close();
        cfg = c;
        cfgKey = c.key();
        mqtt = new MqttLite(this);
        try {
            mqtt.connect(c.host, c.port, c.tls, c.user, c.pass, "sigen-" + me, timeoutMs);
            mqtt.subscribe(c.topic + "/res/" + me, 1);
            mqtt.subscribe(c.topic + "/status", 1);
            lastError = null;
        } catch (IOException e) {
            lastError = e.getMessage();
            mqtt = null;
            cfgKey = null;
            throw e;
        }
    }

    synchronized void close() {
        if (mqtt != null) mqtt.close();
        mqtt = null;
        cfgKey = null;
    }

    /** Zapytanie HTTP przez chmure. path = "/api/live?x=1". */
    Response request(Config c, String method, String path, Map<String, String> headers, byte[] body, int timeoutMs)
            throws IOException {
        ensure(c, Math.min(timeoutMs, 10000));
        String id = hex(6);
        Pending p = new Pending();
        pending.put(id, p);
        try {
            StringBuilder j = new StringBuilder("{\"id\":").append(q(id)).append(",\"m\":").append(q(method))
                    .append(",\"p\":").append(q(path)).append(",\"h\":{");
            boolean first = true;
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getValue() == null) continue;
                    if (!first) j.append(',');
                    j.append(q(e.getKey().toLowerCase())).append(':').append(q(e.getValue()));
                    first = false;
                }
            }
            j.append("},\"b\":").append(body == null || body.length == 0 ? "null"
                    : q(Base64.getEncoder().encodeToString(body))).append('}');
            MqttLite m;
            synchronized (this) {
                m = mqtt;
            }
            if (m == null) throw new IOException("brak połączenia z chmurą");
            m.publish(cfg.topic + "/req/" + me, j.toString().getBytes(StandardCharsets.UTF_8), 1);
            if (!p.done.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                throw new IOException("serwer nie odpowiada przez chmurę (wyłączony albo brak internetu w domu)");
            }
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            for (int i = 0; i < p.of; i++) all.write(p.parts.get(i));
            byte[] data = all.toByteArray();
            if (Boolean.TRUE.equals(p.head.get("z"))) data = gunzip(data);
            Response r = new Response();
            Object s = p.head.get("s");
            r.status = s instanceof Number ? ((Number) s).intValue() : 502;
            Object h = p.head.get("h");
            if (h instanceof Map) {
                for (Map.Entry<?, ?> e : ((Map<?, ?>) h).entrySet()) {
                    List<String> vals = new ArrayList<>();
                    if (e.getValue() instanceof List) {
                        for (Object o : (List<?>) e.getValue()) vals.add(String.valueOf(o));
                    } else if (e.getValue() != null) {
                        vals.add(String.valueOf(e.getValue()));
                    }
                    r.headers.put(String.valueOf(e.getKey()).toLowerCase(), vals);
                }
            }
            r.body = data;
            return r;
        } catch (InterruptedException e) {
            throw new IOException("przerwano");
        } finally {
            pending.remove(id);
        }
    }

    @Override
    public void onMessage(String topic, byte[] payload) {
        if (topic.endsWith("/status")) {
            serverStatus = new String(payload, StandardCharsets.UTF_8);
            return;
        }
        Object o;
        try {
            o = new MiniJson(new String(payload, StandardCharsets.UTF_8)).value();
        } catch (RuntimeException e) {
            return;
        }
        if (!(o instanceof Map)) return;
        Map<?, ?> d = (Map<?, ?>) o;
        Pending p = pending.get(String.valueOf(d.get("id")));
        if (p == null) return;
        synchronized (p) {
            int n = ((Number) d.get("n")).intValue();
            p.of = ((Number) d.get("of")).intValue();
            if (n == 0) {
                @SuppressWarnings("unchecked") Map<String, Object> head = (Map<String, Object>) d;
                p.head = head;
            }
            Object b = d.get("b");
            p.parts.put(n, b == null ? new byte[0] : Base64.getDecoder().decode(String.valueOf(b)));
            if (p.head != null && p.parts.size() == p.of) p.done.countDown();
        }
    }

    @Override
    public void onLost(Exception e) {
        lastError = "zerwane połączenie z chmurą: " + e.getMessage();
        synchronized (this) {
            cfgKey = null;          // nastepne zapytanie polaczy od nowa
        }
    }

    private String hex(int bytes) {
        byte[] b = new byte[bytes];
        rnd.nextBytes(b);
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }

    private static byte[] gunzip(byte[] d) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(d))) {
            ByteArrayOutputStream o = new ByteArrayOutputStream(d.length * 4);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return o.toByteArray();
        }
    }

    static String q(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    /** Minimalny parser JSON (obiekty, tablice, napisy, liczby, true/false/null). */
    static final class MiniJson {
        private final String s;
        private int i;

        MiniJson(String s) {
            this.s = s;
        }

        Object value() {
            ws();
            char c = s.charAt(i);
            if (c == '{') {
                i++;
                Map<String, Object> m = new LinkedHashMap<>();
                ws();
                if (s.charAt(i) == '}') {
                    i++;
                    return m;
                }
                while (true) {
                    ws();
                    String k = str();
                    ws();
                    i++;                                // :
                    m.put(k, value());
                    ws();
                    if (s.charAt(i++) == '}') return m;
                }
            }
            if (c == '[') {
                i++;
                List<Object> l = new ArrayList<>();
                ws();
                if (s.charAt(i) == ']') {
                    i++;
                    return l;
                }
                while (true) {
                    l.add(value());
                    ws();
                    if (s.charAt(i++) == ']') return l;
                }
            }
            if (c == '"') return str();
            if (s.startsWith("true", i)) {
                i += 4;
                return Boolean.TRUE;
            }
            if (s.startsWith("false", i)) {
                i += 5;
                return Boolean.FALSE;
            }
            if (s.startsWith("null", i)) {
                i += 4;
                return null;
            }
            int st = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            String num = s.substring(st, i);
            if (num.isEmpty()) throw new IllegalArgumentException("JSON");
            return num.contains(".") || num.contains("e") || num.contains("E") ? (Object) Double.parseDouble(num)
                    : (Object) Long.parseLong(num);
        }

        private void ws() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        private String str() {
            StringBuilder b = new StringBuilder();
            i++;                                        // "
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c == '\\') {
                    char e = s.charAt(i++);
                    switch (e) {
                        case 'n': b.append('\n'); break;
                        case 't': b.append('\t'); break;
                        case 'r': b.append('\r'); break;
                        case 'b': b.append('\b'); break;
                        case 'f': b.append('\f'); break;
                        case 'u':
                            b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                            break;
                        default: b.append(e);
                    }
                } else {
                    b.append(c);
                }
            }
        }
    }
}
