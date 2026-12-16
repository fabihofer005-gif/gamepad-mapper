"""Baut catalog/games.json für den Store-Reiter von PadMapper.

Läuft täglich als GitHub Action:
- pro Kategorie viele Kandidaten: Play-Store-Suche, Play-Store-Kategorieseiten, feste Auswahl (seeds.json)
- nur Spiele mit passendem Play-Store-Genre
- sortiert nach Beliebtheit:
    * aktuell  = neue Downloads pro Tag (aus dem Verlauf in catalog/history.json;
                 solange der Verlauf noch fehlt: Downloads pro Tag seit Erscheinen)
    * insgesamt = Downloads gesamt
- oben drei Sonderreihen: Gerade beliebt, Neu & angesagt, Beliebteste aller Zeiten
Schlägt etwas fehl, bleibt der alte Katalog stehen.
"""
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from datetime import datetime, timezone, timedelta

from google_play_scraper import app as gp_app

LANG = "de"
COUNTRY = "at"
PER_SECTION = 20
CANDIDATES = 45
UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

ACTION, ADV, ARC, RACE, RPG, SIM, SPORT, STRAT, PUZ = (
    "GAME_ACTION", "GAME_ADVENTURE", "GAME_ARCADE", "GAME_RACING", "GAME_ROLE_PLAYING",
    "GAME_SIMULATION", "GAME_SPORTS", "GAME_STRATEGY", "GAME_PUZZLE",
)

# (Deutsch, Englisch, Suchbegriffe, erlaubte Genres, Play-Store-Kategorieseiten)
SECTIONS = [
    ("Shooter", "Shooters", ["fps shooter", "shooter online", "sniper game"], {ACTION}, [ACTION]),
    ("Battle Royale", "Battle royale", ["battle royale"], {ACTION}, []),
    ("Extraction & Taktik", "Extraction & tactical", ["extraction shooter", "tactical shooter", "arena breakout", "delta force"], {ACTION}, []),
    ("MOBA", "MOBA", ["moba", "moba 5v5"], {ACTION, STRAT}, []),
    ("Rennspiele", "Racing", ["racing game", "drift racing", "rennspiel"], {RACE}, [RACE]),
    ("Fußball", "Football", ["fußball spiel", "football soccer game"], {SPORT}, []),
    ("Basketball & Sport", "Basketball & sports", ["basketball game", "tennis game", "sports game"], {SPORT}, [SPORT]),
    ("Rollenspiele", "Role-playing", ["rpg", "mmorpg", "open world rpg"], {RPG}, [RPG]),
    ("Action-RPG & Souls-like", "Action RPG & souls-like", ["action rpg", "souls like", "hack and slash"], {RPG, ACTION}, []),
    ("Anime & Gacha", "Anime & gacha", ["anime rpg", "gacha game", "anime open world"], {RPG, ACTION, ADV}, []),
    ("Open World", "Open world", ["open world game", "open world"], {ACTION, ADV, RPG}, []),
    ("Abenteuer", "Adventure", ["adventure game", "story adventure"], {ADV}, [ADV]),
    ("Kampfspiele", "Fighting", ["fighting game", "kampfspiel"], {ACTION, ARC}, []),
    ("Horror", "Horror", ["horror game", "survival horror"], {ACTION, ADV, PUZ}, []),
    ("Survival & Crafting", "Survival & crafting", ["survival crafting", "survival game", "sandbox crafting"], {ACTION, ADV, SIM}, []),
    ("Jump'n'Run & Plattformer", "Platformers", ["platformer", "jump and run"], {ACTION, ADV, ARC}, []),
    ("Arcade & Retro", "Arcade & retro", ["retro arcade game", "arcade game"], {ARC, ACTION}, [ARC]),
    ("Strategie", "Strategy", ["strategy game", "strategiespiel", "tower defense"], {STRAT}, [STRAT]),
    ("Simulation", "Simulation", ["simulator game", "driving simulator"], {SIM}, [SIM]),
]

# Themen-Filter: Bei diesen Kategorien muss das Spiel (Titel, Kurzbeschreibung oder Beschreibung)
# auch wirklich zum Thema passen – sonst stehen überall nur die meistgeladenen Shooter oben.
KEYWORDS = {
    "Battle Royale": ["battle royale", "battle-royale", "last one standing", "letzter überlebender"],
    "Extraction & Taktik": ["extraction", "extrahier", "evakuier", "evac", "tarkov", "taktisch", "tactical", "loot and extract"],
    "Kampfspiele": ["fighting game", "kampfspiel", "prügel", "beat 'em", "beat em", "martial art", "kampfkunst",
                    "boxing", "boxen", "mma", "street fighter", "tekken", "mortal kombat", "shadow fight"],
    "Horror": ["horror", "grusel", "zombie", "scary", "unheimlich"],
    "Survival & Crafting": ["survival", "überleben", "crafting", "craft", "sandbox", "bauen"],
    "Jump'n'Run & Plattformer": ["platformer", "plattform", "jump", "springe", "runner", "lauf"],
    "Anime & Gacha": ["anime", "gacha", "manga", "waifu"],
    "Action-RPG & Souls-like": ["action rpg", "action-rpg", "actionrpg", "hack and slash", "hack & slash", "souls", "dungeon", "kampfsystem", "combat"],
    "Open World": ["open world", "open-world", "offene welt", "offenen welt"],
}


# Gelegenheits- und Kinderspiele, die man nicht mit Controller spielt, fliegen überall raus
# (außer sie stehen in der festen Auswahl)
CASUAL = [
    "talking tom", "talking angela", "subway surf", "subway princess", "temple run", "aha games", "avatar world",
    "pk xd", "toca ", "für kinder", "for kids", "kids", "baby", "kleinkind", "idle", "tycoon", "merge",
    "clicker", "10k+", "offline spiele", "spiele für 2", "decor", "makeover", "dress up", "anziehen",
    "princess", "prinzessin", "endless runner", "hyper casual", "pou", "my talking",
]


# Spiele, die trotz passender Wörter nicht in eine Kategorie gehören
EXCLUDE = {
    "Kampfspiele": {"com.supercell.brawlstars", "jp.pokemon.pokemonunite"},
}


def casual(d):
    text = (str(d.get("title") or "") + " " + str(d.get("summary") or "")).lower()
    return any(k in text for k in CASUAL)


def matches(sec, d):
    kws = KEYWORDS.get(sec)
    if not kws:
        return True
    text = " ".join(str(d.get(k) or "") for k in ("title", "summary", "description")).lower()
    return any(k in text for k in kws)


ID_RE = re.compile(r"/store/apps/details\?id=([A-Za-z0-9._]+)")


def page_ids(url):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "de-AT,de;q=0.9"})
    html = urllib.request.urlopen(req, timeout=20).read().decode("utf-8", "ignore")
    out = []
    for m in ID_RE.finditer(html):
        if m.group(1) not in out:
            out.append(m.group(1))
    return out


def search_ids(q):
    return page_ids("https://play.google.com/store/search?" + urllib.parse.urlencode(
        {"q": q, "c": "apps", "hl": LANG, "gl": COUNTRY.upper()}))


def category_ids(cat):
    return page_ids("https://play.google.com/store/apps/category/%s?hl=%s&gl=%s" % (cat, LANG, COUNTRY.upper()))


cache = {}


def details(pkg):
    if pkg in cache:
        return cache[pkg]
    try:
        d = gp_app(pkg, lang=LANG, country=COUNTRY)
    except Exception as ex:
        print("app fail", pkg, ex, file=sys.stderr)
        d = None
    cache[pkg] = d
    time.sleep(0.3)
    return d


def installs_of(d):
    for k in ("realInstalls", "minInstalls"):
        v = d.get(k)
        if isinstance(v, (int, float)) and v > 0:
            return int(v)
    s = re.sub(r"[^0-9]", "", str(d.get("installs") or ""))
    return int(s) if s else 0


MONTHS = {"jan": 1, "feb": 2, "mär": 3, "mar": 3, "apr": 4, "mai": 5, "may": 5, "jun": 6, "jul": 7,
          "aug": 8, "sep": 9, "okt": 10, "oct": 10, "nov": 11, "dez": 12, "dec": 12}


def released_of(d):
    s = str(d.get("released") or "").strip().lower()
    if not s:
        return None
    m = re.match(r"(\d{1,2})\.(\d{1,2})\.(\d{4})", s)
    if m:
        return datetime(int(m.group(3)), int(m.group(2)), int(m.group(1)), tzinfo=timezone.utc)
    m = re.match(r"(\d{1,2})\.?\s+([a-zä]{3})[a-zä]*\.?\s+(\d{4})", s)  # 3. März 2020
    if m and m.group(2) in MONTHS:
        return datetime(int(m.group(3)), MONTHS[m.group(2)], int(m.group(1)), tzinfo=timezone.utc)
    m = re.match(r"([a-z]{3})[a-z]*\.?\s+(\d{1,2}),\s+(\d{4})", s)  # Mar 3, 2020
    if m and m.group(1) in MONTHS:
        return datetime(int(m.group(3)), MONTHS[m.group(1)], int(m.group(2)), tzinfo=timezone.utc)
    return None


def entry(pkg, d):
    icon = d["icon"].split("=")[0] + "=s256" if "googleusercontent" in d["icon"] else d["icon"]
    return {
        "pkg": pkg,
        "name": d.get("title") or pkg,
        "icon": icon,
        "genre": d.get("genre") or "",
        "score": round(float(d.get("score") or 0), 1),
    }


def main():
    now = datetime.now(timezone.utc)
    today = now.strftime("%Y-%m-%d")
    try:
        seeds = json.load(open("catalog/seeds.json", encoding="utf-8"))
        seed_map = {s["de"]: [g["pkg"] for g in s["games"]] for s in seeds.get("sections", [])}
    except Exception:
        seed_map = {}
    try:
        history = json.load(open("catalog/history.json", encoding="utf-8"))
    except Exception:
        history = {}

    cat_cache = {}

    def cat_ids(c):
        if c not in cat_cache:
            try:
                cat_cache[c] = category_ids(c)
            except Exception as ex:
                print("category fail", c, ex, file=sys.stderr)
                cat_cache[c] = []
        return cat_cache[c]

    # ---------- Kandidaten je Kategorie ----------
    pool = {}  # pkg -> details (nur Spiele, die in mindestens einer Kategorie passen)
    per_section = []
    for de, en, queries, genres, cats in SECTIONS:
        fixed = set(seed_map.get(de, []))
        ids = list(fixed)
        for q in queries:
            try:
                ids += search_ids(q)
            except Exception as ex:
                print("search fail", q, ex, file=sys.stderr)
            time.sleep(1)
        for c in cats:
            ids += cat_ids(c)
        cand, seen = [], set()
        for pkg in ids:
            if pkg in seen:
                continue
            seen.add(pkg)
            if len(cand) >= CANDIDATES:
                break
            d = details(pkg)
            if not d or not d.get("icon"):
                continue
            if str(d.get("genreId") or "").upper() not in genres:
                continue
            if pkg in EXCLUDE.get(de, ()):
                continue
            if pkg not in fixed and (casual(d) or not matches(de, d)):
                continue
            cand.append(pkg)
            pool[pkg] = d
        per_section.append((de, en, cand))
        print(de, "Kandidaten", len(cand))

    # ---------- Beliebtheit ----------
    total_inst = {}
    trend = {}
    released = {}
    for pkg, d in pool.items():
        inst = installs_of(d)
        total_inst[pkg] = inst
        rel = released_of(d)
        released[pkg] = rel
        h = [x for x in history.get(pkg, []) if x[0] != today]
        h.append([today, inst])
        h = h[-15:]
        history[pkg] = h
        # aktuell: neue Downloads pro Tag über die letzten ~7 Tage (wenn der Verlauf reicht)
        old = None
        for day, v in h:
            dt = datetime.strptime(day, "%Y-%m-%d").replace(tzinfo=timezone.utc)
            if (now - dt).days >= 3:
                old = (dt, v)
        if old and inst >= old[1]:
            days = max(1, (now - old[0]).days)
            trend[pkg] = (inst - old[1]) / days
        else:
            # Ersatz, bis genug Verlauf da ist: Downloads pro Tag seit Erscheinen (bevorzugt neue Hits)
            age = max(60, (now - rel).days) if rel else 3650
            trend[pkg] = inst / age

    def by_trend(pkgs):
        return sorted(pkgs, key=lambda p: (trend.get(p, 0), total_inst.get(p, 0)), reverse=True)

    sections = []
    every = list(pool.keys())
    hot = by_trend(every)[:PER_SECTION]
    new_hits = by_trend([p for p in every if released[p] and (now - released[p]).days <= 180])[:PER_SECTION]
    all_time = sorted(every, key=lambda p: total_inst.get(p, 0), reverse=True)[:PER_SECTION]
    for de, en, lst in (
        ("Gerade beliebt", "Trending now", hot),
        ("Neu & angesagt", "New & trending", new_hits),
        ("Beliebteste aller Zeiten", "Most popular of all time", all_time),
    ):
        if lst:
            sections.append({"de": de, "en": en, "games": [entry(p, pool[p]) for p in lst]})
    for de, en, cand in per_section:
        top = by_trend(cand)[:PER_SECTION]
        if top:
            sections.append({"de": de, "en": en, "games": [entry(p, pool[p]) for p in top]})

    total = sum(len(s["games"]) for s in sections)
    if total < 40:
        print("Zu wenige Spiele gefunden – alter Katalog bleibt.", file=sys.stderr)
        return

    # Verlauf nur für Spiele behalten, die wir gerade sehen (oder kürzlich gesehen haben)
    cutoff = (now - timedelta(days=30)).strftime("%Y-%m-%d")
    history = {p: h for p, h in history.items() if h and h[-1][0] >= cutoff}
    with open("catalog/history.json", "w", encoding="utf-8") as f:
        json.dump(history, f, separators=(",", ":"))

    out = {"version": 3, "updated": today, "sections": sections}

    # Neuerscheinungen für die Glocke: wirklich neue Spiele (höchstens 60 Tage alt), die noch nicht gemeldet wurden
    try:
        rel = json.load(open("news/releases.json", encoding="utf-8"))
    except Exception:
        rel = {"items": []}
    known = {r["pkg"] for r in rel["items"]}
    for s in sections:
        for g in s["games"]:
            r = released.get(g["pkg"])
            if g["pkg"] in known or not r or (now - r).days > 60:
                continue
            rel["items"].insert(0, {"pkg": g["pkg"], "name": g["name"], "icon": g["icon"],
                                    "section_de": s["de"], "section_en": s["en"], "date": today})
            known.add(g["pkg"])
    rel["items"] = rel["items"][:40]
    with open("news/releases.json", "w", encoding="utf-8") as f:
        json.dump(rel, f, ensure_ascii=False, indent=1)

    with open("catalog/games.json", "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    print("ok", total, "Spiele in", len(sections), "Reihen")


if __name__ == "__main__":
    main()
