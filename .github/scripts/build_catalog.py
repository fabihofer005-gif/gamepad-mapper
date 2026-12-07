"""Baut catalog/games.json für den Store-Reiter von PadMapper.

Läuft wöchentlich als GitHub Action:
- feste Auswahl je Kategorie aus catalog/seeds.json
- dazu neue Spiele aus der Play-Store-Suche je Kategorie
- pro Spiel Titel, Symbol-Adresse, Genre und Bewertung
Schlägt etwas fehl, bleibt der alte Katalog stehen.
"""
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from datetime import datetime, timezone

from google_play_scraper import app as gp_app

LANG = "de"
COUNTRY = "at"
PER_SECTION = 16
UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

QUERIES = {
    "Shooter": ["fps shooter", "shooter controller"],
    "Battle Royale": ["battle royale"],
    "MOBA": ["moba"],
    "Rennspiele": ["racing game controller", "rennspiel"],
    "Sport": ["fußball spiel", "basketball"],
    "Rollenspiele": ["open world rpg", "action rpg controller"],
    "Abenteuer": ["adventure game controller"],
}

ID_RE = re.compile(r"/store/apps/details\?id=([A-Za-z0-9._]+)")


def search_ids(q):
    url = "https://play.google.com/store/search?" + urllib.parse.urlencode(
        {"q": q, "c": "apps", "hl": LANG, "gl": COUNTRY.upper()}
    )
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "de"})
    html = urllib.request.urlopen(req, timeout=20).read().decode("utf-8", "ignore")
    out = []
    for m in ID_RE.finditer(html):
        if m.group(1) not in out:
            out.append(m.group(1))
    return out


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


def game_entry(pkg, name_hint=None, require_game=False):
    d = details(pkg)
    if not d or not d.get("icon"):
        return None
    if require_game and not str(d.get("genreId") or "").upper().startswith("GAME"):
        return None
    icon = d["icon"].split("=")[0] + "=s256" if "googleusercontent" in d["icon"] else d["icon"]
    return {
        "pkg": pkg,
        "name": d.get("title") or name_hint or pkg,
        "icon": icon,
        "genre": d.get("genre") or "",
        "score": round(float(d.get("score") or 0), 1),
    }


def main():
    seeds = json.load(open("catalog/seeds.json", encoding="utf-8"))
    sections = []
    for sec in seeds["sections"]:
        games, seen = [], set()
        for g in sec["games"]:
            e = game_entry(g["pkg"], g.get("name"))
            if e and e["pkg"] not in seen:
                games.append(e)
                seen.add(e["pkg"])
        for q in QUERIES.get(sec["de"], []):
            try:
                ids = search_ids(q)
            except Exception as ex:
                print("search fail", q, ex, file=sys.stderr)
                ids = []
            for pkg in ids:
                if len(games) >= PER_SECTION:
                    break
                if pkg in seen:
                    continue
                e = game_entry(pkg, require_game=True)
                if e:
                    games.append(e)
                    seen.add(pkg)
            time.sleep(1)
        print(sec["de"], len(games))
        if games:
            sections.append({"de": sec["de"], "en": sec.get("en", sec["de"]), "games": games})
    total = sum(len(s["games"]) for s in sections)
    if total < 20:
        print("Zu wenige Spiele gefunden – alter Katalog bleibt.", file=sys.stderr)
        return
    out = {"version": 2, "updated": datetime.now(timezone.utc).strftime("%Y-%m-%d"), "sections": sections}
    with open("catalog/games.json", "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    print("ok", total)


if __name__ == "__main__":
    main()
