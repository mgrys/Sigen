"""
1.38.0: zdalny dostep przez chmure MQTT (np. HiveMQ Cloud, darmowy plan) - bez tunelu / VPN na telefonie.

Przekaznik HTTP przez brokera: klient (aplikacja Android, tools/relay_proxy.py) wysyla zapytanie HTTP jako wiadomosc MQTT,
ten modul wykonuje je lokalnie na http://127.0.0.1:<port> i odsyla odpowiedz. Dzieki temu dzialaja WSZYSTKIE strony
i API, a serwer nie musi byc widoczny z internetu (laczy sie tylko na zewnatrz, do brokera, TLS 8883).

Tematy (<t> = config.ini [chmura] temat, domyslnie sigen/<losowy id>):
  <t>/status          online / offline (retained, LWT) + wersja
  <t>/req/<klient>    zapytanie: {"id", "m": metoda, "p": sciezka?query, "h": {naglowki}, "b": base64 tresci}
  <t>/res/<klient>    odpowiedz (w czesciach): {"id", "s": status, "h": {...}, "z": gzip?, "n": nr czesci, "of": liczba,
                      "b": base64 czesci}
Bezpieczenstwo:
  - dostep do brokera = uzytkownik i haslo z config.ini (TLS); temat z losowym id,
  - zapytania z chmury sa traktowane jak z innego urzadzenia (naglowek X-Sigen-Relay -> access.is_local = False):
    zmiany tylko po PIN-ie (ciasteczko sesji przechodzi przez przekaznik),
  - [chmura] sterowanie = nie (domyslnie) - przez chmure tylko podglad (GET); POST/PUT/DELETE odrzucane.
Ustawienia: config.ini, sekcja [chmura] (host, port, uzytkownik, haslo, temat, sterowanie).
"""
import base64
import gzip
import json
import secrets
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor

try:                                   # import na poziomie modulu - PyInstaller dolacza biblioteke
    import paho.mqtt.client as mqtt
except ImportError:  # pragma: no cover
    mqtt = None

PORT = 8000
VERSION = "?"
CHUNK = 192 * 1024          # bajtow na wiadomosc (po base64 ~256 KB) - darmowe plany brokerow maja limity rozmiaru
TIMEOUT = 25                # s na wykonanie zapytania lokalnie
MAX_BODY = 8 * 1024 * 1024  # wieksze odpowiedzi odrzucane (413)
PASS_REQ = ("cookie", "content-type", "accept", "user-agent", "if-none-match")
PASS_RES = ("content-type", "set-cookie", "cache-control", "etag", "location")
RELAY_HEADER = "X-Sigen-Relay"

state = {"enabled": False, "connected": False, "error": None, "broker": None, "topic": None,
         "requests": 0, "denied": 0, "last_ts": None, "bytes_out": 0, "control": False}
_pool = ThreadPoolExecutor(max_workers=4, thread_name_prefix="relay")


def load_cfg():
    """Wersja publiczna: config.ini, sekcja [chmura] (plik w folderze danych)."""
    import config
    g = lambda k, d="": config.get("chmura", k, d)
    if not g("host") or g("wlaczone", "tak").lower() in ("nie", "no", "0", "false"):
        return None
    topic = g("temat").strip("/")
    if not topic:                                  # pierwszy start - losowy temat zapisany w config.ini
        topic = "sigen/" + secrets.token_hex(8)
        try:
            cp = config.load()
            if not cp.has_section("chmura"):
                cp.add_section("chmura")
            cp.set("chmura", "temat", topic)
            config.save_parser(cp)
            config.CFG.set("chmura", "temat", topic)
        except Exception:  # noqa: BLE001
            pass
    try:
        port = int(g("port", "8883") or 8883)
    except ValueError:
        port = 8883
    return {"host": g("host"), "port": port, "user": g("uzytkownik"), "password": g("haslo"),
            "tls": g("tls", "tak").lower() not in ("nie", "no", "0", "false"), "topic": topic,
            "control": g("sterowanie", "nie").lower() in ("tak", "yes", "1", "true"),
            "ca": config.get("siec", "plik_certyfikatow")}


def status():
    s = dict(state)
    s.pop("password", None)
    return s


def _local(req, control):
    """Wykonanie zapytania na lokalnym serwerze. Zwraca (status, naglowki, tresc)."""
    m = str(req.get("m") or "GET").upper()
    p = str(req.get("p") or "/")
    if not p.startswith("/") or "://" in p:
        return 400, {"content-type": "text/plain; charset=utf-8"}, "zła ścieżka".encode()
    if m not in ("GET", "HEAD") and not control:
        state["denied"] += 1
        body = json.dumps({"ok": False, "error": "przez chmurę tylko podgląd – zmiany włączysz w config.ini "
                                                 "([chmura] sterowanie = tak) albo w sieci domowej"}, ensure_ascii=False)
        return 403, {"content-type": "application/json"}, body.encode()
    data = base64.b64decode(req["b"]) if req.get("b") else None
    hdr = {k: v for k, v in (req.get("h") or {}).items() if k.lower() in PASS_REQ}
    hdr[RELAY_HEADER] = "1"
    hdr["Accept-Encoding"] = "identity"
    r = urllib.request.Request(f"http://127.0.0.1:{PORT}{p}", data=data, method=m, headers=hdr)
    try:
        with urllib.request.urlopen(r, timeout=TIMEOUT) as resp:
            body = resp.read(MAX_BODY + 1)
            st, h = resp.status, resp.headers
    except urllib.error.HTTPError as e:
        body, st, h = e.read(MAX_BODY + 1), e.code, e.headers
    except Exception as e:  # noqa: BLE001
        return 502, {"content-type": "text/plain; charset=utf-8"}, f"serwer nie odpowiada: {e}".encode()
    if len(body) > MAX_BODY:
        return 413, {"content-type": "text/plain; charset=utf-8"}, "odpowiedź za duża".encode()
    out = {}
    for k in PASS_RES:
        v = h.get_all(k) if hasattr(h, "get_all") else h.get(k)
        if v:
            out[k] = v if k == "set-cookie" else v[0] if isinstance(v, list) else v
    return st, out, body


def _handle(cl, base, client_id, payload):
    try:
        req = json.loads(payload)
        rid = req.get("id")
    except Exception:  # noqa: BLE001
        return
    st, h, body = _local(req, state["control"])
    z = len(body) > 1024 and not str(h.get("content-type", "")).startswith(("image/", "application/zip"))
    if z:
        body = gzip.compress(body, 5)
    parts = [body[i:i + CHUNK] for i in range(0, len(body), CHUNK)] or [b""]
    t = f"{base}/res/{client_id}"
    for n, part in enumerate(parts):
        msg = {"id": rid, "n": n, "of": len(parts), "b": base64.b64encode(part).decode()}
        if n == 0:
            msg.update(s=st, h=h, z=z)
        cl.publish(t, json.dumps(msg), qos=1)
        state["bytes_out"] += len(part)
    state["requests"] += 1
    state["last_ts"] = int(time.time())


def loop():
    """Watek: polaczenie z brokerem i obsluga zapytan. Bez config.ini - nic nie robi."""
    c = load_cfg()
    if not c:
        state.update(enabled=False, error="chmura wyłączona (config.ini: [chmura] host)")
        return
    import ssl
    if mqtt is None:
        state.update(enabled=True, error="brak biblioteki: pip install paho-mqtt")
        return
    base = c["topic"]
    state.update(enabled=True, broker=f"{c['host']}:{c['port']}", topic=base, control=c["control"])
    cid = "sigen-srv-" + secrets.token_hex(3)
    try:
        cl = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id=cid)
    except AttributeError:                      # paho-mqtt 1.x
        cl = mqtt.Client(client_id=cid)
    if c["user"]:
        cl.username_pw_set(c["user"], c["password"])
    if c["tls"]:
        cl.tls_set(ca_certs=c.get("ca") or None, cert_reqs=ssl.CERT_REQUIRED)
    st_t = f"{base}/status"
    cl.will_set(st_t, json.dumps({"online": False}), qos=1, retain=True)

    def on_connect(client, _u, _f, rc, *_a):
        ok = (rc == 0) if isinstance(rc, int) else not getattr(rc, "is_failure", False)
        state.update(connected=ok, error=None if ok else f"broker odrzucił połączenie: {rc}")
        if ok:
            client.publish(st_t, json.dumps({"online": True, "ver": VERSION, "ts": int(time.time()),
                                             "control": c["control"]}), qos=1, retain=True)
            client.subscribe(f"{base}/req/+", qos=1)

    def on_disconnect(_client, _u, *_a):
        state.update(connected=False)

    def on_message(client, _u, msg):
        client_id = msg.topic.rsplit("/", 1)[-1]
        _pool.submit(_handle, client, base, client_id, msg.payload)

    cl.on_connect, cl.on_disconnect, cl.on_message = on_connect, on_disconnect, on_message
    cl.reconnect_delay_set(5, 300)
    while True:
        try:
            cl.connect(c["host"], c["port"], keepalive=60)
            cl.loop_forever(retry_first_connection=True)
        except Exception as e:  # noqa: BLE001
            state.update(connected=False, error=f"{e}")
            time.sleep(30)
