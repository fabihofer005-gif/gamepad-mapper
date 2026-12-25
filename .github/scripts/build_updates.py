"""Baut catalog/updates.json (deutsch) und catalog/updates_en.json (englisch): die letzten Neuerungen ("Was ist neu") pro Spiel aus dem Play Store.

Läuft zweimal am Tag als GitHub Action. Spiele: alle aus catalog/games.json plus catalog/extra.json.
Pro Spiel: Version, Datum des letzten Updates und der Text "Was ist neu" (gekürzt, ohne HTML).
Schlägt etwas fehl, bleibt die alte Datei stehen.
"""
import html
import json
import re
import sys
import time
import urllib.request
from datetime import datetime, timezone

from google_play_scraper import app as gp_app

# Sprache -> (Datei, Accept-Language)
LANGS = {
    "de": ("catalog/updates.json", "de-AT,de;q=0.9"),
    "en": ("catalog/updates_en.json", "en-US,en;q=0.9"),
}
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


UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
WHATS_NEW = re.compile(r'<div itemprop="description">(.*?)</div>', re.S)
YT_EMBED = re.compile(r'youtube\.com/embed/([A-Za-z0-9_-]{11})')
# Nur der Trailer-Knopf des Spiels selbst (nicht Videos ähnlicher Spiele weiter unten auf der Seite)
YT_TRAILER = re.compile(r'data-trailer-url="https://www\.youtube\.com/embed/([A-Za-z0-9_-]{11})')


def page_info(pkg, lang):
    """Aus der Play-Store-Seite: Text unter "Neuerungen" und die YouTube-ID des Trailers."""
    url = "https://play.google.com/store/apps/details?id=%s&hl=%s&gl=%s" % (pkg, lang, COUNTRY.upper())
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": LANGS[lang][1]})
    with urllib.request.urlopen(req, timeout=20) as r:
        page = r.read(3_000_000).decode("utf-8", "replace")
    m = WHATS_NEW.search(page)
    y = YT_TRAILER.search(page)
    return (clean(m.group(1)) if m else ""), (y.group(1) if y else "")


def yt_from_scraper(d):
    v = d.get("video") or ""
    m = YT_EMBED.search(v)
    return m.group(1) if m else ""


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
    try:
        # Neuerscheinungen in der Glocke, auch wenn sie nicht mehr im Katalog stehen
        pkgs += [i["pkg"] for i in json.load(open("news/releases.json", encoding="utf-8")).get("items", [])]
    except Exception:
        pass
    seen, out = set(), []
    for p in pkgs:
        if isinstance(p, str) and PKG_RE.match(p) and p not in seen:
            seen.add(p)
            out.append(p)
    return out


def build(lang):
    path = LANGS[lang][0]
    try:
        old = json.load(open(path, encoding="utf-8")).get("games", {})
    except Exception:
        old = {}
    games = {}
    ok = 0
    for pkg in packages():
        try:
            d = gp_app(pkg, lang=lang, country=COUNTRY)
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
        yt = yt_from_scraper(d)
        if not text or not yt:
            try:
                t2, y2 = page_info(pkg, lang)
                text = text or t2
                yt = yt or y2
            except Exception as ex:
                print("html fail", pkg, ex, file=sys.stderr)
        # Großes Titelbild (Feature-Grafik) für den PS5-artigen Hintergrund in PadDeck
        hero = d.get("headerImage") or d.get("videoImage") or ""
        if not (isinstance(hero, str) and hero.startswith("https://") and ("googleusercontent.com" in hero or "ytimg.com" in hero)):
            hero = ""
        # Mehr Infos für die Spielkarte im Store
        def img_ok(u):
            return isinstance(u, str) and u.startswith("https://") and "googleusercontent.com" in u
        shots = [u for u in (d.get("screenshots") or []) if img_ok(u)][:4]
        extra = {
            "name": str(d.get("title") or "")[:120],
            "genre": str(d.get("genre") or "")[:40],
            "sum": clean(d.get("summary"))[:240],
            "dev": str(d.get("developer") or "")[:60],
            "inst": str(d.get("installs") or "")[:20],
            "age": str(d.get("contentRating") or "")[:30],
            "rel": str(d.get("released") or "")[:20],
            "shots": shots,
        }
        if text or date or yt or hero:
            games[pkg] = {"v": str(d.get("version") or "")[:40], "date": date, "text": text, "yt": yt, "hero": hero, **extra}
        time.sleep(0.3)
    if ok < 10:
        print("Zu wenige Antworten – alte Datei bleibt.", file=sys.stderr)
        return
    out = {"version": 1, "updated": datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M"), "games": games}
    with open(path, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    print("ok", lang, len(games))


def main():
    for lang in LANGS:
        build(lang)


if __name__ == "__main__":
    main()
