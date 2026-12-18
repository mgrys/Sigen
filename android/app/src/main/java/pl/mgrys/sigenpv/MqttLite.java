package pl.mgrys.sigenpv;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * 1.38: minimalny klient MQTT 3.1.1 (bez bibliotek): TLS, uzytkownik / haslo, SUBSCRIBE i PUBLISH QoS 0/1, PING.
 * Wystarcza do przekaznika przez chmure (CloudRelay) - jedno polaczenie, kilka tematow.
 */
final class MqttLite {
    interface Listener {
        void onMessage(String topic, byte[] payload);

        void onLost(Exception e);
    }

    private final Listener listener;
    private Socket sock;
    private OutputStream out;
    private volatile boolean alive;
    private int nextId = 1;
    private int keepAlive = 30;

    MqttLite(Listener l) {
        listener = l;
    }

    boolean isConnected() {
        return alive;
    }

    void connect(String host, int port, boolean tls, String user, String pass, String clientId, int timeoutMs)
            throws IOException {
        Socket s;
        if (tls) {
            Socket raw = new Socket();
            raw.connect(new InetSocketAddress(host, port), timeoutMs);
            // TLS na gotowym gniezdzie z nazwa hosta: SNI + sprawdzenie nazwy w certyfikacie
            SSLSocket t = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                    .createSocket(raw, host, port, true);
            javax.net.ssl.SSLParameters p = t.getSSLParameters();
            p.setEndpointIdentificationAlgorithm("HTTPS");
            t.setSSLParameters(p);
            t.startHandshake();
            s = t;
        } else {
            s = new Socket();
            s.connect(new InetSocketAddress(host, port), timeoutMs);
        }
        s.setSoTimeout(timeoutMs);
        sock = s;
        out = s.getOutputStream();
        DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));

        ByteArrayOutputStream v = new ByteArrayOutputStream();
        str(v, "MQTT");
        v.write(4);                                             // 3.1.1
        int flags = 0x02;                                       // clean session
        if (user != null && !user.isEmpty()) flags |= 0x80;
        if (pass != null && !pass.isEmpty()) flags |= 0x40;
        v.write(flags);
        v.write(keepAlive >> 8);
        v.write(keepAlive & 0xFF);
        str(v, clientId);
        if ((flags & 0x80) != 0) str(v, user);
        if ((flags & 0x40) != 0) str(v, pass);
        send(0x10, v.toByteArray());

        int type = in.readUnsignedByte();
        int len = readLen(in);
        byte[] ack = new byte[len];
        in.readFully(ack);
        if ((type >> 4) != 2 || len < 2) throw new IOException("brak CONNACK");
        if (ack[1] != 0) {
            close();
            String[] why = {"", "zła wersja protokołu", "zły identyfikator", "broker niedostępny",
                    "zły użytkownik lub hasło", "brak uprawnień"};
            int rc = ack[1] & 0xFF;
            throw new IOException("broker odrzucił połączenie: " + (rc < why.length ? why[rc] : "kod " + rc));
        }
        s.setSoTimeout(0);
        alive = true;
        Thread r = new Thread(() -> readLoop(in), "mqtt-read");
        r.setDaemon(true);
        r.start();
        Thread p = new Thread(this::pingLoop, "mqtt-ping");
        p.setDaemon(true);
        p.start();
    }

    void subscribe(String topic, int qos) throws IOException {
        ByteArrayOutputStream v = new ByteArrayOutputStream();
        int id = id();
        v.write(id >> 8);
        v.write(id & 0xFF);
        str(v, topic);
        v.write(qos);
        send(0x82, v.toByteArray());
    }

    void publish(String topic, byte[] payload, int qos) throws IOException {
        ByteArrayOutputStream v = new ByteArrayOutputStream();
        str(v, topic);
        if (qos > 0) {
            int id = id();
            v.write(id >> 8);
            v.write(id & 0xFF);
        }
        v.write(payload);
        send(0x30 | (qos > 0 ? 0x02 : 0), v.toByteArray());
    }

    void close() {
        alive = false;
        try {
            if (out != null) send(0xE0, new byte[0]);           // DISCONNECT
        } catch (IOException ignored) {
        }
        try {
            if (sock != null) sock.close();
        } catch (IOException ignored) {
        }
    }

    private synchronized int id() {
        int i = nextId;
        nextId = nextId >= 65535 ? 1 : nextId + 1;
        return i;
    }

    private synchronized void send(int header, byte[] body) throws IOException {
        if (out == null) throw new IOException("brak połączenia");
        ByteArrayOutputStream b = new ByteArrayOutputStream(body.length + 5);
        b.write(header);
        int n = body.length;
        do {
            int d = n % 128;
            n /= 128;
            if (n > 0) d |= 0x80;
            b.write(d);
        } while (n > 0);
        b.write(body);
        out.write(b.toByteArray());
        out.flush();
    }

    private static void str(ByteArrayOutputStream v, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        v.write(b.length >> 8);
        v.write(b.length & 0xFF);
        v.write(b);
    }

    private static int readLen(InputStream in) throws IOException {
        int mul = 1, val = 0, d;
        do {
            d = in.read();
            if (d < 0) throw new EOFException();
            val += (d & 127) * mul;
            mul *= 128;
        } while ((d & 128) != 0);
        return val;
    }

    private void readLoop(DataInputStream in) {
        try {
            while (alive) {
                int h = in.readUnsignedByte();
                int len = readLen(in);
                byte[] b = new byte[len];
                in.readFully(b);
                if ((h >> 4) == 3) {                            // PUBLISH
                    int qos = (h >> 1) & 3;
                    int tl = ((b[0] & 0xFF) << 8) | (b[1] & 0xFF);
                    String topic = new String(b, 2, tl, StandardCharsets.UTF_8);
                    int pos = 2 + tl;
                    if (qos > 0) {
                        int pid = ((b[pos] & 0xFF) << 8) | (b[pos + 1] & 0xFF);
                        pos += 2;
                        send(0x40, new byte[]{(byte) (pid >> 8), (byte) (pid & 0xFF)});   // PUBACK
                    }
                    byte[] pl = new byte[len - pos];
                    System.arraycopy(b, pos, pl, 0, pl.length);
                    try {
                        listener.onMessage(topic, pl);
                    } catch (RuntimeException ignored) {
                    }
                }
                // CONNACK/PUBACK/SUBACK/PINGRESP - nic do zrobienia
            }
        } catch (Exception e) {
            if (alive) {
                alive = false;
                close();
                listener.onLost(e);
            }
        }
    }

    private void pingLoop() {
        while (alive) {
            try {
                Thread.sleep(keepAlive * 1000L / 2);
                if (alive) send(0xC0, new byte[0]);
            } catch (Exception e) {
                if (alive) {
                    alive = false;
                    close();
                    listener.onLost(e);
                }
                return;
            }
        }
    }
}
