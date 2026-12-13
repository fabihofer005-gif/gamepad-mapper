"""Baut catalog/updates.json: die letzten Neuerungen ("Was ist neu") pro Spiel aus dem Play Store.

Läuft zweimal am Tag als GitHub Action. Spiele: alle aus catalog/games.json plus catalog/extra.json.
Pro Spiel: Version, Datum des letzten Updates und der Text "Was ist neu" (gekürzt, ohne HTML).
Schlägt etwas fehl, bleibt die alte Datei stehen.
"""
import html
import json
import re
import sys
import time
from datetime import datetime, timezone

from google_play_scraper import app as gp_app

LANG = "de"
COUNTRY = "at"
MAX_TEXT = 700
PKG_RE = re.compile(r"^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$")


def clean(text):
    if not text:
        return ""
    t = re.sub(r"<br\s*/?>", "\n", text, flags=re.I)
    t = re.sub(r"<[^>]+>", "", t)
    t = html.unescape(t)
    t = re.sub(r"[ \t]+", " ", t)
    t = re.sub(r"\n{3,}", "\n\n", t).strip()
    if len(t) > MAX_TEXT:
        t = t[:MAX_TEXT].rsplit(" ", 1)[0] + " …"
    return t


def packages():
    pkgs = []
    try:
        cat = json.load(open("catalog/games.json", encoding="utf-8"))
        pkgs += [g["pkg"] for s in cat.get("sections", []) for g in s.get("games", [])]
    except Exception as ex:
        print("Katalog fehlt", ex, file=sys.stderr)
    try:
        pkgs += json.load(open("catalog/extra.json", encoding="utf-8")).get("packages", [])
    except Exception:
        pass
    seen, out = set(), []
    for p in pkgs:
        if isinstance(p, str) and PKG_RE.match(p) and p not in seen:
            seen.add(p)
            out.append(p)
    return out


def main():
    try:
        old = json.load(open("catalog/updates.json", encoding="utf-8")).get("games", {})
    except Exception:
        old = {}
    games = {}
    ok = 0
    for pkg in packages():
        try:
            d = gp_app(pkg, lang=LANG, country=COUNTRY)
        except Exception as ex:
            print("fail", pkg, ex, file=sys.stderr)
            if pkg in old:
                games[pkg] = old[pkg]
            time.sleep(0.3)
            continue
        ok += 1
        ts = d.get("updated")
        date = datetime.fromtimestamp(int(ts), timezone.utc).strftime("%Y-%m-%d") if ts else ""
        text = clean(d.get("recentChanges"))
        if text or date:
            games[pkg] = {"v": str(d.get("version") or "")[:40], "date": date, "text": text}
        time.sleep(0.3)
    if ok < 10:
        print("Zu wenige Antworten – alte Datei bleibt.", file=sys.stderr)
        return
    out = {"version": 1, "updated": datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M"), "games": games}
    with open("catalog/updates.json", "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    print("ok", len(games))


if __name__ == "__main__":
    main()
