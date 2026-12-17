"""
Pstryk - oficjalne API dla klientow Pstryka (TYLKO ODCZYT): licznik operatora (pobor / oddanie),
koszty godzinowe z rozbiciem i ceny godzinowe brutto.

Modul jest opcjonalny: dziala tylko, gdy podano klucz API (aplikacja Pstryk -> Integracje).
Bez klucza aplikacja dziala dokladnie jak wczesniej (ceny z PSE + taryfa).
Dane trafiaja do tabeli pstryk_hour (1 wiersz = 1 godzina, ts = poczatek godziny, unix UTC).
API ma limity zapytan - w normalnej pracy 1 zapytanie co 15 min.
"""
import datetime as dt
import json
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

URL = "https://api.pstryk.pl/integrations/meter-data/unified-metrics/"
INTERVAL = 900          # s miedzy synchronizacjami
BACKFILL_DAYS = 35      # tyle dni wstecz uzupelniane z API (brakujace dni)
CHUNK_DAYS = 7          # dni na jedno zapytanie przy uzupelnianiu historii
RATE_PAUSE = 1800       # s przerwy po przekroczeniu limitu zapytan (HTTP 429)

METER = {"imp": "energy_active_import_register", "exp": "energy_active_export_register"}
COST = {"cost": "energy_import_cost", "sold": "energy_sold_value", "energy_net": "energy_cost_net",
        "dist_var": "var_dist_cost_net", "dist_fix": "fix_dist_cost_net", "service": "service_cost_net",
        "excise": "excise", "vat": "vat", "power_fee": "power_fee_cost_net"}
PRICE = {"price_gross": "price_gross", "price_pros": "price_prosumer_gross"}
VALUE_COLS = list(METER) + list(COST) + list(PRICE)
COLS = ["ts", "day"] + VALUE_COLS + ["updated"]
SUM_COLS = list(METER) + list(COST)

state = {"enabled": False, "ok": None, "last": None, "error": None, "backfill": None}
_lock = threading.Lock()


class PstrykError(Exception):
    def __init__(self, msg, code=None):
        super().__init__(msg)
        self.code = code


def status():
    with _lock:
        return dict(state)


def enabled():
    with _lock:
        return state["enabled"]


def _set(**kw):
    with _lock:
        state.update(kw)


# --- API --------------------------------------------------------------------
def fetch(key, params):
    req = urllib.request.Request(f"{URL}?{urllib.parse.urlencode(params)}",
                                 headers={"Authorization": key, "Accept": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=40) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        msg = {401: "zły klucz API", 403: "brak dostępu (klucz)", 404: "zły klucz albo brak licznika / umowy",
               429: "przekroczony limit zapytań"}.get(e.code, f"HTTP {e.code}")
        raise PstrykError(msg, e.code) from e
    except (urllib.error.URLError, TimeoutError, OSError) as e:
        import netssl
        raise PstrykError(f"brak połączenia z API Pstryk: {netssl.explain(getattr(e, 'reason', e))}") from e


def _iso(ts):
    return dt.datetime.fromtimestamp(ts, dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def _ts(s):
    return int(dt.datetime.fromisoformat(s.replace("Z", "+00:00")).timestamp())


def _num(v):
    try:
        return None if v is None else float(v)
    except (TypeError, ValueError):
        return None


def parse(payload):
    """Ramki godzinowe -> wiersze {kolumna: wartosc}."""
    now = int(time.time())
    out = []
    for fr in payload.get("frames") or []:
        if not isinstance(fr, dict) or "start" not in fr:
            continue
        m = fr.get("metrics") or {}
        mv, c, p = m.get("meter_values") or {}, m.get("cost") or {}, m.get("pricing") or {}
        ts = _ts(fr["start"])
        row = {"ts": ts, "day": time.strftime("%Y-%m-%d", time.localtime(ts)), "updated": now}
        row.update({k: _num(mv.get(f)) for k, f in METER.items()})
        row.update({k: _num(c.get(f)) for k, f in COST.items()})
        row.update({k: _num(p.get(f)) for k, f in PRICE.items()})
        out.append(row)
    return out


# --- baza ---------------------------------------------------------------------
def _q(c):
    return f'"{c}"'


def upsert(con, rows):
    """Zastapienie godzin nowszymi danymi (licznik operatora uzupelnia sie z opoznieniem)."""
    if not rows:
        return
    cols = ", ".join(_q(c) for c in COLS)
    marks = ", ".join("?" * len(COLS))
    for r in rows:
        con.execute("DELETE FROM pstryk_hour WHERE ts = ?", (r["ts"],))
        con.execute(f"INSERT INTO pstryk_hour ({cols}) VALUES ({marks})", [r.get(c) for c in COLS])
    con.commit()


def load(con, start, end):
    cols = ", ".join(_q(c) for c in COLS)
    rows = con.execute(f"SELECT {cols} FROM pstryk_hour WHERE ts >= ? AND ts < ? ORDER BY ts",
                       (start, end)).fetchall()
    return [dict(zip(COLS, r)) for r in rows]


def summary(rows):
    """Sumy z godzin, ktore maja juz dane licznika/kosztu."""
    done = [r for r in rows if r.get("imp") is not None or r.get("cost") is not None]
    s = {k: round(sum(r.get(k) or 0 for r in done), 4) for k in SUM_COLS}
    s["hours"] = len(done)
    s["last_ts"] = done[-1]["ts"] if done else None
    # oplaty stale (dystrybucja stala, oplata handlowa, oplata mocowa) - netto; brutto orientacyjnie z VAT 23 %
    s["fixed_net"] = round(s["dist_fix"] + s["service"] + s["power_fee"], 4)
    s["fixed_gross"] = round(s["fixed_net"] * 1.23, 2)
    s["balance"] = round(s["cost"] - s["sold"], 2)
    return s


def prices(rows, n=4):
    pts = [{"ts": r["ts"], "t": time.strftime("%H:00", time.localtime(r["ts"])), "price": r["price_gross"],
            "pros": r["price_pros"]} for r in rows if r.get("price_gross") is not None]
    cheap = sorted(pts, key=lambda p: p["price"])[:n]
    return {"points": pts, "cheapest": [{"hour": p["t"], "buy": round(p["price"], 4)}
                                        for p in sorted(cheap, key=lambda p: p["ts"])]}


# --- synchronizacja -----------------------------------------------------------
def _midnight(d):
    return int(time.mktime(d.timetuple()))


def sync_window(key, con, start, end):
    d = fetch(key, {"metrics": "meter_values,cost,pricing", "resolution": "hour",
                    "window_start": _iso(start), "window_end": _iso(end)})
    rows = parse(d)
    upsert(con, rows)
    return len(rows)


_tried = set()          # dni, ktore API juz zwrocilo (takze puste - np. przed umowa z Pstrykiem); reset przy zmianie klucza


def missing_days(con, days=BACKFILL_DAYS):
    """1.37.6: dni z ostatnich `days` (bez wczoraj i dzis - te bierze zwykla synchronizacja), dla ktorych brakuje
    odczytow licznika (mniej niz 20 godzin z poborem) i ktorych jeszcze nie pobierano."""
    today = dt.date.today()
    out = []
    for i in range(days, 1, -1):
        d = today - dt.timedelta(days=i)
        if d in _tried:
            continue
        t0 = _midnight(d)
        t1 = _midnight(d + dt.timedelta(days=1))
        n = con.execute("SELECT COUNT(*) FROM pstryk_hour WHERE ts >= ? AND ts < ? AND imp IS NOT NULL", (t0, t1)).fetchone()
        if not n or n[0] < 20:
            out.append(d)
    return out


def backfill(key, con, days=BACKFILL_DAYS):
    """Uzupelnienie historii. 1.37.6: pobiera tylko brakujace dni (wczesniej - wszystko albo nic: gdy po pierwszej
    paczce API odpowiedzialo bledem / limitem, starsze dni juz byly i reszta miesiaca nigdy sie nie dociagala)."""
    miss = missing_days(con, days)
    n = 0
    while miss:
        first = miss[0]
        run = [first]
        for d in miss[1:]:
            if d == run[-1] + dt.timedelta(days=1) and len(run) < CHUNK_DAYS:
                run.append(d)
            else:
                break
        n += sync_window(key, con, _midnight(run[0]), _midnight(run[-1] + dt.timedelta(days=1)))
        _tried.update(run)
        miss = miss[len(run):]
        _set(backfill=f"historia: {n} h" + (f", zostało {len(miss)} dni" if miss else ""))
        if miss:
            time.sleep(3)
    return n


FAST_PAUSE = 180
on_new_prices = None     # funkcja bez argumentow - wolana raz, gdy pojawia sie ceny na jutro (app.py: przeliczenie planu)


def _tomorrow_prices(con, today):
    """Czy sa juz ceny Pstryka na jutro (min. 20 godzin z cena)."""
    t0 = _midnight(today + dt.timedelta(days=1))
    r = con.execute("SELECT COUNT(*) FROM pstryk_hour WHERE ts >= ? AND ts < ? AND price_gross IS NOT NULL",
                    (t0, t0 + 25 * 3600)).fetchone()
    return bool(r and (r[0] or 0) >= 20)


_wake = threading.Event()


def wake():
    """1.31.1: zapis klucza w Ustawieniach - synchronizacja od razu (bez restartu i bez czekania 5 min)."""
    _wake.set()


def _sleep(s):
    _wake.wait(s)
    _wake.clear()


def test_key(key):
    """1.31.1: sprawdzenie klucza - ceny z ostatnich 3 godzin. (ok, opis)."""
    now = int(time.time()) // 3600 * 3600
    try:
        d = fetch(key, {"metrics": "pricing", "resolution": "hour", "window_start": _iso(now - 3 * 3600), "window_end": _iso(now + 3600)})
    except PstrykError as e:
        return False, str(e)
    except Exception as e:  # noqa: BLE001
        return False, f"{type(e).__name__}: {e}"
    n = len(d.get("frames") or []) if isinstance(d, dict) else 0
    return True, f"klucz działa – Pstryk odpowiada ({n} godz. cen)"


def loop(get_key, db_connect):
    """get_key() -> klucz API lub '' (sprawdzany przy kazdej synchronizacji)."""
    backfilled = False
    last_key = None
    while True:
        key = (get_key() or "").strip()
        if key != last_key:                 # 1.31.1: nowy klucz - od nowa (historia, status)
            backfilled, last_key = False, key
            _tried.clear()
            _set(ok=None, error=None, last=None)
        _set(enabled=bool(key))
        if not key:
            _sleep(300)
            continue
        pause = INTERVAL
        con = None
        try:
            con = db_connect()
            # 1.37.6: brakujace dni uzupelniane przy starcie i raz na dobe (po bledzie / limicie - przy kolejnej synchronizacji)
            if backfilled != dt.date.today():
                backfill(key, con)
                backfilled = dt.date.today()
            today = dt.date.today()
            # wczoraj (licznik doplywa z opoznieniem) .. koniec jutra (ceny na jutro po ok. 14:00)
            had = _tomorrow_prices(con, today)
            n = sync_window(key, con, _midnight(today - dt.timedelta(days=1)), _midnight(today + dt.timedelta(days=2)))
            _set(ok=True, last=int(time.time()), error=None, hours=n)
            have = _tomorrow_prices(con, today)
            # 1.104: ceny na jutro pojawiaja sie ok. 14:00 - w oknie 13:30-16:00 czesciej (co 3 min), az beda
            if not have and dt.time(13, 30) <= dt.datetime.now().time() <= dt.time(16, 0):
                pause = FAST_PAUSE
            if have and not had and on_new_prices:
                _set(tomorrow_ts=int(time.time()))
                try:
                    on_new_prices()
                except Exception as e:  # noqa: BLE001
                    print(f"pstryk: on_new_prices: {e}")
        except PstrykError as e:
            _set(ok=False, error=str(e))
            if e.code == 429:
                pause = RATE_PAUSE
        except Exception as e:  # noqa: BLE001 - blad bazy/parsowania nie zatrzymuje aplikacji
            _set(ok=False, error=str(e))
        finally:
            if con is not None:
                try:
                    con.close()
                except Exception:  # noqa: BLE001
                    pass
        _sleep(pause)
