"""
1.36: taryfy dystrybucyjne grup G (operator i grupa w Ustawieniach, [ceny] operator / taryfa) - strefy i stawki.

Kazda grupa: strefy (etykiety), stawka sieciowa zmienna netto per strefa, oplata sieciowa stala netto (1f/3f) i regula
"ktora strefa w danej godzinie" (czas lokalny, dzien roboczy / sobota / niedziela-swieto, miesiac).

Zrodla (stawki 2026):
  - TAURON Dystrybucja: taryfa 2026 (DRE.WRE.4211.54.8.2025) - jak w zbiorze URE (davo22/polish-electricity-tariffs);
    stawki z pliku maja pierwszenstwo (aktualizacja), ponizej wartosci wbudowane.
  - PGE Dystrybucja: taryfa 2026, tekst jednolity od 1.02.2026 (pgedystrybucja.pl - aktualne stawki, brutto / 1,23),
    godziny G12e z pgedystrybucja.pl/taryfaelastyczna (oddzialy Bialystok, Lublin, Lodz, Rzeszow, Skarzysko-Kamienna,
    Warszawa, Zamosc).
  1.37: Energa-Operator (taryfa 2026, wyciag + informacja o stawkach brutto), Enea Operator (wyciag z taryfy
    1.10-31.12.2026 + informacja o stawkach brutto od 1.02.2026), Stoen Operator (taryfa 2026; stawki z opublikowanych
    stawek brutto z oplatami jakosciowa / OZE / kogeneracyjna, przeliczone na netto; G12eko od 1.10.2026).
Oplaty systemowe (jakosciowa / OZE / kogeneracyjna) - wspolne dla wszystkich OSD (taryfa PSE), w prices.load_tariff.
"""

SUMMER = range(4, 10)          # 1.04-30.09 (podzial lato / zima w taryfach)


def _in(h, ranges):
    """h (godzina 0-23) w ktoryms z przedzialow [a, b) - b < a oznacza przejscie przez polnoc."""
    for a, b in ranges:
        if (a <= h < b) if a < b else (h >= a or h < b):
            return True
    return False


# --- reguly stref: f(t: datetime lokalny, kind: 'work' | 'sat' | 'hol') -> klucz strefy -----------------------------
def _g11(t, kind):
    return "all"


def _g12_tauron(t, kind):
    return "night" if _in(t.hour, [(13, 15), (22, 6)]) else "day"


def _g12_pge(t, kind):
    mid = (15, 17) if t.month in SUMMER else (13, 15)
    return "night" if _in(t.hour, [mid, (22, 6)]) else "day"


def _g12w(base):
    def f(t, kind):
        if kind != "work":
            return "offpeak"
        return "offpeak" if base(t, kind) == "night" else "peak"
    return f


def _g12as(t, kind):
    return "night" if _in(t.hour, [(22, 6)]) else "day"


def _g12n_pge(t, kind):
    if kind == "hol":                       # niedziele i swieta - cala doba
        return "night"
    return "night" if _in(t.hour, [(1, 5)]) else "day"     # pon-sob 1-5


G12E_OFF = {1: [(13, 15)], 2: [(13, 15)], 3: [(11, 15)], 4: [(10, 17)], 5: [(9, 17)], 6: [(9, 17)], 7: [(9, 17)],
            8: [(9, 17)], 9: [(10, 17)], 10: [(11, 15)], 11: [(13, 15)], 12: [(13, 15)]}


def _g12e_pge(t, kind):
    if kind != "work":
        return "offpeak"
    return "offpeak" if _in(t.hour, G12E_OFF[t.month] + [(22, 6)]) else "peak"


def _g13_tauron(t, kind):
    if kind != "work":
        return "off_peak"
    if 7 <= t.hour < 13:
        return "morning_peak"
    if _in(t.hour, [(19, 22)] if t.month in SUMMER else [(16, 21)]):
        return "afternoon_peak"
    return "off_peak"


def _g13s_tauron(t, kind):
    season = "summer" if t.month in SUMMER else "winter"
    day = "workday" if kind == "work" else "holiday"
    h = t.hour
    if _in(h, [(21, 7)]):
        z = "night"
    elif _in(h, [(9, 17)] if season == "summer" else [(10, 15)]):
        z = "day_offpeak"
    else:
        z = "day_peak"
    return f"{season}_{day}.{z}"


def _flat_g13s(nested):
    return {f"{sd}.{z}": v for sd, zz in nested.items() for z, v in zz.items()}


G13S_LABELS = {"day_offpeak": "dzienna pozaszczytowa", "day_peak": "dzienna szczytowa", "night": "nocna"}
G13S_SD = {"summer_workday": "lato, dzień roboczy", "summer_holiday": "lato, dzień wolny",
           "winter_workday": "zima, dzień roboczy", "winter_holiday": "zima, dzień wolny"}

L_DN = {"day": "dzienna", "night": "nocna"}
L_PO = {"peak": "szczytowa", "offpeak": "pozaszczytowa"}

OPERATORS = {
    "tauron": {
        "name": "TAURON Dystrybucja",
        "source": "taryfa TAURON Dystrybucja 2026",
        "groups": {
            "G11": {"name": "G11 – całodobowa", "labels": {"all": "całodobowa"}, "rule": _g11,
                    "dist": {"all": 0.2464}, "fixed": {"1ph": 7.38, "3ph": 10.86},
                    "hours": "cała doba"},
            "G12": {"name": "G12 – dzień / noc", "labels": L_DN, "rule": _g12_tauron,
                    "dist": {"day": 0.2841, "night": 0.0558}, "fixed": {"1ph": 7.38, "3ph": 10.86},
                    "hours": "nocna: 13–15 i 22–6 (codziennie)"},
            "G12w": {"name": "G12w – noc + weekend", "labels": L_PO, "rule": _g12w(_g12_tauron),
                     "dist": {"peak": 0.3298, "offpeak": 0.0512}, "fixed": {"1ph": 7.38, "3ph": 10.86},
                     "hours": "pozaszczytowa: pn–pt 13–15 i 22–6, soboty, niedziele i święta cała doba"},
            "G12as": {"name": "G12as – antysmogowa", "labels": L_DN, "rule": _g12as, "as": True,
                      "dist": {"day": 0.2464, "night_within_baseline": 0.2464, "night_above_baseline": 0.0246},
                      "fixed": {"1ph": 14.76, "3ph": 21.72},
                      "hours": "nocna: 22–6; tania stawka nocna tylko ponad zużycie nocne z tego samego okresu roku poprzedniego"},
            "G13": {"name": "G13 – trzystrefowa", "rule": _g13_tauron,
                    "labels": {"morning_peak": "szczyt przedpołudniowy", "afternoon_peak": "szczyt popołudniowy",
                               "off_peak": "pozostałe"},
                    "dist": {"morning_peak": 0.2203, "afternoon_peak": 0.3898, "off_peak": 0.0392},
                    "fixed": {"1ph": 7.38, "3ph": 10.86},
                    "hours": "pn–pt: przedpołudniowy 7–13, popołudniowy lato 19–22 / zima 16–21; reszta i dni wolne – pozostałe"},
            "G13s": {"name": "G13s – trzystrefowa sezonowa", "rule": _g13s_tauron, "nested": True,
                     "dist": {"summer_workday": {"day_offpeak": 0.1, "day_peak": 0.2842, "night": 0.1094},
                              "summer_holiday": {"day_offpeak": 0.04, "day_peak": 0.1176, "night": 0.1094},
                              "winter_workday": {"day_offpeak": 0.1999, "day_peak": 0.3332, "night": 0.1094},
                              "winter_holiday": {"day_offpeak": 0.12, "day_peak": 0.196, "night": 0.1094}},
                     "fixed": {"1ph": 7.38, "3ph": 10.86},
                     "hours": "nocna 21–7; dzienna pozaszczytowa lato 9–17 / zima 10–15; reszta – dzienna szczytowa; "
                              "stawki inne w dni robocze i wolne"},
        },
    },
    "pge": {
        "name": "PGE Dystrybucja",
        "source": "taryfa PGE Dystrybucja 2026 (tekst jednolity od 1.02.2026)",
        "groups": {
            "G11": {"name": "G11 – całodobowa", "labels": {"all": "całodobowa"}, "rule": _g11,
                    "dist": {"all": 0.3469}, "fixed": {"1ph": 5.5041, "3ph": 9.9837}, "hours": "cała doba"},
            "G12": {"name": "G12 – dzień / noc", "labels": L_DN, "rule": _g12_pge,
                    "dist": {"day": 0.4014, "night": 0.0765}, "fixed": {"1ph": 8.5041, "3ph": 14.3984},
                    "hours": "nocna: 22–6 oraz zima (X–III) 13–15, lato (IV–IX) 15–17 (codziennie)"},
            "G12w": {"name": "G12w – noc + weekend", "labels": L_PO, "rule": _g12w(_g12_pge),
                     "dist": {"peak": 0.4276, "offpeak": 0.0845}, "fixed": {"1ph": 9.1463, "3ph": 14.9837},
                     "hours": "pozaszczytowa: pn–pt jak G12 (22–6, zima 13–15, lato 15–17), soboty, niedziele i święta cała doba"},
            "G12n": {"name": "G12n – noc + niedziela", "labels": L_DN, "rule": _g12n_pge,
                     "dist": {"day": 0.347, "night": 0.0347}, "fixed": {"1ph": 8.5041, "3ph": 14.3984},
                     "hours": "nocna: pn–sob 1–5, niedziele i święta cała doba"},
            "G12as": {"name": "G12as – antysmogowa", "labels": L_DN, "rule": _g12as, "as": True,
                      "dist": {"day": 0.3469, "night_within_baseline": 0.3469, "night_above_baseline": 0.0489},
                      "fixed": {"1ph": 11.0, "3ph": 19.9593},
                      "hours": "nocna: 22–6; tania stawka nocna tylko ponad zużycie nocne z tego samego okresu roku poprzedniego"},
            "G12e": {"name": "G12e – elastyczna (prosumenci)", "labels": L_PO, "rule": _g12e_pge,
                     "dist": {"peak": 0.3851, "offpeak": 0.0349}, "fixed": {"1ph": 29.9593, "3ph": 29.9593},
                     "hours": "pozaszczytowa pn–pt: 22–6 oraz I, II, XI, XII 13–15; III, X 11–15; IV, IX 10–17; V–VIII 9–17; "
                              "soboty, niedziele i święta cała doba"},
        },
    },
}

# --- 1.37: Energa, Enea, Stoen --------------------------------------------------------------------------------------
def _g12r_energa(t, kind):
    return "offpeak" if _in(t.hour, [(13, 16), (22, 7)]) else "peak"


def _g12w_enea(t, kind):
    if kind != "work":
        return "offpeak"
    return "offpeak" if _in(t.hour, [(21, 6)]) else "peak"


def _g12w_stoen(t, kind):
    if kind != "work":
        return "offpeak"
    return "offpeak" if _in(t.hour, [(22, 6)]) else "peak"


def _sezon(t, kind):
    """Enea G12sezON / Stoen G12eko: strefa zalecanego poboru IV-IX 4-6 i 9-17, X-III 22-6 i 11-13 (codziennie)."""
    rng = [(4, 6), (9, 17)] if t.month in SUMMER else [(22, 6), (11, 13)]
    return "rec" if _in(t.hour, rng) else "other"


G13A = {   # Enea G13active: miesiac -> (strefa zalecanego ograniczania, strefa zalecanego poboru); reszta - pozostale
    1: ([(7, 10), (15, 20)], [(23, 6)]), 2: ([(7, 9), (16, 21)], [(23, 6)]), 3: ([(6, 9), (16, 23)], [(10, 16)]),
    4: ([(6, 9), (18, 23)], [(10, 16)]), 5: ([(6, 9), (18, 23)], [(9, 17)]), 6: ([(6, 9), (18, 23)], [(9, 17)]),
    7: ([(6, 9), (18, 23)], [(9, 17)]), 8: ([(6, 9), (18, 23)], [(9, 17)]), 9: ([(6, 9), (17, 23)], [(10, 16)]),
    10: ([(7, 9), (16, 23)], [(10, 16)]), 11: ([(7, 9), (14, 21)], [(23, 6)]), 12: ([(7, 10), (13, 20)], [(23, 6)]),
}


def _g13active(t, kind):
    restr, cons = G13A[t.month]
    if _in(t.hour, cons):
        return "rec"
    return "restr" if _in(t.hour, restr) else "other"


L_REC = {"rec": "zalecany pobór", "other": "pozostałe godziny"}
L_G13A = {"rec": "zalecany pobór", "other": "pozostałe godziny", "restr": "zalecane ograniczanie"}
AS_NOTE = "nocna: 22–6; tania stawka nocna tylko ponad zużycie nocne z tego samego okresu roku poprzedniego"

OPERATORS["energa"] = {
    "name": "Energa-Operator",
    "source": "taryfa Energa-Operator 2026",
    "groups": {
        "G11": {"name": "G11 – całodobowa", "labels": {"all": "całodobowa"}, "rule": _g11,
                "dist": {"all": 0.3485}, "fixed": {"1ph": 7.83, "3ph": 11.77}, "hours": "cała doba"},
        "G12": {"name": "G12 – dzień / noc", "labels": L_DN, "rule": _g12_tauron,
                "dist": {"day": 0.3844, "night": 0.0827}, "fixed": {"1ph": 14.35, "3ph": 20.17},
                "hours": "nocna: 13–15 i 22–6 (codziennie)"},
        "G12w": {"name": "G12w – noc + weekend", "labels": L_PO, "rule": _g12w(_g12_tauron),
                 "dist": {"peak": 0.4017, "offpeak": 0.0851}, "fixed": {"1ph": 14.35, "3ph": 20.17},
                 "hours": "nocna: pn–pt 13–15 i 22–6, soboty, niedziele i święta cała doba"},
        "G12r": {"name": "G12r – Ekonomiczna Dolina", "labels": L_PO, "rule": _g12r_energa,
                 "dist": {"peak": 0.364, "offpeak": 0.0879}, "fixed": {"1ph": 14.35, "3ph": 20.17},
                 "hours": "pozaszczytowa: 13–16 i 22–7 (codziennie)"},
        "G12as": {"name": "G12as – antysmogowa", "labels": L_DN, "rule": _g12as, "as": True,
                  "dist": {"day": 0.3485, "night_within_baseline": 0.3485, "night_above_baseline": 0.0338},
                  "fixed": {"1ph": 15.66, "3ph": 23.54}, "hours": AS_NOTE},
    },
}
OPERATORS["enea"] = {
    "name": "Enea Operator",
    "source": "taryfa Enea Operator 2026 (od 1.10.2026)",
    "groups": {
        "G11": {"name": "G11 – całodobowa", "labels": {"all": "całodobowa"}, "rule": _g11,
                "dist": {"all": 0.2456}, "fixed": {"1ph": 7.45, "3ph": 10.41}, "hours": "cała doba"},
        "G12": {"name": "G12 – dzień / noc", "labels": L_DN, "rule": _g12_tauron,
                "dist": {"day": 0.2779, "night": 0.0913}, "fixed": {"1ph": 9.59, "3ph": 14.56},
                "hours": "nocna: 13–15 i 22–6 – typowo; taryfa: 8 kolejnych godzin z 22–7 i 2 kolejne z 13–17, "
                         "dokładne godziny ustala operator (sprawdź na umowie / liczniku)"},
        "G12w": {"name": "G12w – noc + weekend", "labels": L_PO, "rule": _g12w_enea,
                 "dist": {"peak": 0.2702, "offpeak": 0.0813}, "fixed": {"1ph": 16.85, "3ph": 26.23},
                 "hours": "pozaszczytowa: pn–pt 21–6, soboty, niedziele i święta cała doba"},
        "G12as": {"name": "G12as – antysmogowa", "labels": L_DN, "rule": _g12as, "as": True,
                  "dist": {"day": 0.2456, "night_within_baseline": 0.2456, "night_above_baseline": 0.0246},
                  "fixed": {"1ph": 14.9, "3ph": 20.82}, "hours": AS_NOTE},
        "G12sezON": {"name": "G12sezON – sezonowa", "labels": L_REC, "rule": _sezon,
                     "dist": {"rec": 0.0913, "other": 0.2779}, "fixed": {"1ph": 9.59, "3ph": 14.56},
                     "hours": "zalecany pobór: IV–IX 4–6 i 9–17, X–III 22–6 i 11–13 (codziennie)"},
        "G13active": {"name": "G13active – trzystrefowa aktywna", "labels": L_G13A, "rule": _g13active,
                      "dist": {"rec": 0.073, "other": 0.2456, "restr": 0.3032}, "fixed": {"1ph": 9.59, "3ph": 14.56},
                      "hours": "zalecany pobór: XI–II 23–6, III–IV i IX–X 10–16, V–VIII 9–17; zalecane ograniczanie "
                               "rano i wieczorem, godziny co miesiąc (codziennie)"},
    },
}
OPERATORS["stoen"] = {
    "name": "Stoen Operator",
    "source": "taryfa Stoen Operator 2026",
    "groups": {
        "G11": {"name": "G11 – całodobowa", "labels": {"all": "całodobowa"}, "rule": _g11,
                "dist": {"all": 0.2342}, "fixed": {"1ph": 11.46, "3ph": 18.53}, "hours": "cała doba"},
        "G12": {"name": "G12 – dzień / noc", "labels": L_DN, "rule": _g12_tauron,
                "dist": {"day": 0.2545, "night": 0.0555}, "fixed": {"1ph": 11.46, "3ph": 18.53},
                "hours": "nocna: 13–15 i 22–6 (codziennie)"},
        "G12w": {"name": "G12w – noc + weekend", "labels": L_PO, "rule": _g12w_stoen,
                 "dist": {"peak": 0.257, "offpeak": 0.1079}, "fixed": {"1ph": 11.46, "3ph": 18.53},
                 "hours": "pozaszczytowa: pn–pt 22–6, soboty, niedziele i święta cała doba"},
        "G12as": {"name": "G12as – antysmogowa", "labels": L_DN, "rule": _g12as, "as": True,
                  "dist": {"day": 0.2342, "night_within_baseline": 0.2342, "night_above_baseline": 0.0677},
                  "fixed": {"1ph": 22.92, "3ph": 37.05}, "hours": AS_NOTE},
        "G12eko": {"name": "G12eko – sezonowa (od 1.10.2026)", "labels": L_REC, "rule": _sezon,
                   "dist": {"rec": 0.1639, "other": 0.2827}, "fixed": {"1ph": 11.46, "3ph": 18.53},
                   "hours": "zalecany pobór: IV–IX 4–6 i 9–17, X–III 22–6 i 11–13 (codziennie)"},
    },
}

DEFAULT = ("tauron", "G13")


def get(operator, group):
    op = OPERATORS.get(operator) or OPERATORS[DEFAULT[0]]
    g = op["groups"].get(group)
    if g is None:
        operator, group = DEFAULT
        op, g = OPERATORS[operator], OPERATORS[operator]["groups"][group]
    return operator, group, op, g


def catalog():
    """Lista do Ustawien: operatorzy i grupy (bez funkcji)."""
    return {k: {"name": o["name"], "groups": {gk: {"name": g["name"], "hours": g["hours"], "as": bool(g.get("as"))}
                                               for gk, g in o["groups"].items()}}
            for k, o in OPERATORS.items()}


def labels(g):
    if g.get("nested"):
        return {f"{sd}.{z}": f"{G13S_LABELS[z]} ({G13S_SD[sd]})" for sd in G13S_SD for z in G13S_LABELS}
    return dict(g["labels"])


def dist_flat(g, dist=None, as_night="within"):
    """Stawki netto per klucz strefy zwracany przez regule."""
    d = dist or g["dist"]
    if g.get("nested"):
        return _flat_g13s(d)
    if g.get("as"):
        out = {"day": d["day"], "night": d["night_above_baseline" if as_night == "above" else "night_within_baseline"]}
        return out
    return dict(d)
