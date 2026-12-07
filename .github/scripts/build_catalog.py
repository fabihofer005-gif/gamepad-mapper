"""Baut catalog/catalog.json für den Store-Reiter von PadMapper.

Läuft wöchentlich als GitHub Action. Holt pro Kategorie Spiele aus dem Play Store
(Titel, Symbol, Genre, Bewertung). Schlägt etwas fehl, bleibt der alte Katalog stehen.
"""
import json
import os
import sys
import time
from datetime import datetime, timezone

from google_play_scraper import app as gp_app
from google_play_scraper import search as gp_search

LANG = "de"
COUNTRY = "at"

ROWS = [
    {
        "id": "controller",
        "title_de": "Beliebt mit Controller",
        "title_en": "Popular with controllers",
        "seeds": [
            "com.activision.callofduty.shooter", "com.tencent.ig", "com.miHoYo.GenshinImpact",
            "com.HoYoverse.hkrpgoversea", "com.kurogame.wutheringwaves.global", "com.ea.gp.fifamobile",
            "jp.konami.pesam", "com.gameloft.android.ANMP.GloftA9HM", "com.mojang.minecraftpe",
            "com.blizzard.diablo.immortal",
        ],
        "queries": ["controller support games", "gamepad games"],
    },
    {
        "id": "shooter",
        "title_de": "Shooter",
        "title_en": "Shooters",
        "seeds": ["com.activision.callofduty.shooter", "com.activision.callofduty.warzone", "com.axlebolt.standoff2"],
        "queries": ["fps shooter", "shooter game"],
    },
    {
        "id": "battle_royale",
        "title_de": "Battle Royale",
        "title_en": "Battle royale",
        "seeds": ["com.tencent.ig", "com.dts.freefireth", "com.activision.callofduty.warzone"],
        "queries": ["battle royale"],
    },
    {
        "id": "moba",
        "title_de": "MOBA",
        "title_en": "MOBA",
        "seeds": ["com.riotgames.league.wildrift", "com.mobile.legends", "com.levelinfinite.sgameGlobal"],
        "queries": ["moba"],
    },
    {
        "id": "rpg",
        "title_de": "Rollenspiele",
        "title_en": "Role-playing",
        "seeds": ["com.miHoYo.GenshinImpact", "com.HoYoverse.hkrpgoversea", "com.kurogame.wutheringwaves.global",
                  "com.blizzard.diablo.immortal"],
        "queries": ["open world rpg", "action rpg"],
    },
    {
        "id": "sport",
        "title_de": "Sport",
        "title_en": "Sports",
        "seeds": ["com.ea.gp.fifamobile", "jp.konami.pesam", "com.t2ksports.nba2k20and"],
        "queries": ["fußball spiel", "basketball game"],
    },
    {
        "id": "racing",
        "title_de": "Rennspiele",
        "title_en": "Racing",
        "seeds": ["com.gameloft.android.ANMP.GloftA9HM", "com.ea.games.nfs13_row", "com.miniclip.realracing3"],
        "queries": ["racing game", "rennspiel"],
    },
]

PER_ROW = 18


def entry(d):
    genre = d.get("genre") or ""
    icon = d.get("icon") or ""
    if not d.get("appId") or not icon:
        return None
    return {
        "id": d["appId"],
        "title": d.get("title") or d["appId"],
        "icon": icon,
        "genre": genre,
        "score": round(float(d.get("score") or 0), 1),
    }


def is_game(d):
    gid = (d.get("genreId") or "").upper()
    if gid:
        return gid.startswith("GAME")
    return True  # Suchergebnisse haben teils keine genreId


def build():
    rows = []
    cache = {}
    for row in ROWS:
        games = []
        seen = set()
        for pkg in row["seeds"]:
            try:
                d = cache.get(pkg) or gp_app(pkg, lang=LANG, country=COUNTRY)
                cache[pkg] = d
                e = entry(d)
                if e and e["id"] not in seen:
                    games.append(e)
                    seen.add(e["id"])
            except Exception as ex:  # App nicht (mehr) verfügbar
                print("seed fail", pkg, ex, file=sys.stderr)
            time.sleep(0.4)
        for q in row["queries"]:
            try:
                for d in gp_search(q, lang=LANG, country=COUNTRY, n_hits=30):
                    if len(games) >= PER_ROW:
                        break
                    if not is_game(d):
                        continue
                    e = entry(d)
                    if e and e["id"] not in seen:
                        games.append(e)
                        seen.add(e["id"])
            except Exception as ex:
                print("search fail", q, ex, file=sys.stderr)
            time.sleep(0.6)
        if games:
            rows.append({"id": row["id"], "title_de": row["title_de"], "title_en": row["title_en"], "games": games[:PER_ROW]})
        print(row["id"], len(games))
    return rows


def main():
    rows = build()
    total = sum(len(r["games"]) for r in rows)
    if total < 20:
        print("Zu wenige Spiele gefunden – alter Katalog bleibt.", file=sys.stderr)
        sys.exit(0)
    out = {"updated": datetime.now(timezone.utc).strftime("%Y-%m-%d"), "rows": rows}
    os.makedirs("catalog", exist_ok=True)
    with open("catalog/catalog.json", "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    print("ok", total)


if __name__ == "__main__":
    main()
