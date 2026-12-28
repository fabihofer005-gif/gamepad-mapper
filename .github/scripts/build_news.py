"""Baut news/feed.json für den News-Reiter von PadDeck.

Läuft alle 6 Stunden als GitHub Action:
- Schlagzeilen von Mobile-Gaming-Seiten (RSS)
- neueste Videos bekannter Mobile-Gaming-Creator (YouTube-RSS)
Gespeichert werden nur Titel, Quelle, Datum, Vorschaubild und Link – kein Artikeltext.
"""
import html as html_lib
import json
import re
import sys
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime

UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

SITES = [
    ("TouchArcade", "https://toucharcade.com/feed/"),
    ("GamingonPhone", "https://gamingonphone.com/feed/"),
    ("Mobile Gaming Hub", "https://mobilegaminghub.com/feed/"),
    ("Game Rant Mobile", "https://gamerant.com/feed/tag/mobile/"),
    ("TechRadar Mobile Gaming", "https://www.techradar.com/uk/feeds/tag/mobile-gaming"),
]

# YouTube-Handles von Mobile-Gaming-Creatorn (Kanal-ID wird automatisch ermittelt)
CREATORS = [
    "iFerg", "Levinho", "Wynnsanity", "DynamoGaming",
    "JessNoLimit", "TotalGaming093", "iTzSTU4RT", "BobbyPlays", "AnonymousYT",
]

# Emulation und Retro: eigene Reihen, nur Seiten ohne Spiele-Downloads
EMU_SITES = [
    ("Retro Handhelds", "https://retrohandhelds.gg/feed/"),
    ("Retro Dodo", "https://retrododo.com/feed/"),
    ("Time Extension", "https://www.timeextension.com/feeds/latest"),
]
EMU_CREATORS = ["RetroGameCorps", "ETAPRIME", "TechDweeb", "RetroDodo", "RetroHandhelds"]
# Nur von diesen Servern lädt PadDeck Bilder
EMU_IMAGES = (
    "ytimg.com", "storage.ghost.io", "retrododo.com", "retrohandhelds.gg", "images.timeextension.com",
    "rh-handhelds-content.nyc3.cdn.digitaloceanspaces.com",
)

PER_SITE = 8
PER_CREATOR = 2

NS = {
    "atom": "http://www.w3.org/2005/Atom",
    "media": "http://search.yahoo.com/mrss/",
    "yt": "http://www.youtube.com/xml/schemas/2015",
}


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "de,en"})
    return urllib.request.urlopen(req, timeout=25).read()


def iso(dt):
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def rss_image(item, html):
    for tag in ("{http://search.yahoo.com/mrss/}content", "{http://search.yahoo.com/mrss/}thumbnail", "enclosure"):
        for el in item.findall(tag):
            u = el.get("url")
            t = (el.get("type") or "image").lower()
            if u and ("image" in t or u.lower().split("?")[0].endswith((".jpg", ".jpeg", ".png", ".webp"))):
                return u
    m = re.search(r'<img[^>]+src="([^"]+)"', html or "")
    return m.group(1) if m else ""


def small_image(url):
    """Große Originalbilder auf eine kleine Vorschau-Version umstellen (schneller, kleiner)."""
    if not url:
        return url
    if "futurecdn.net" in url:
        # TechRadar: .../ID-1920-80.png -> .../ID-480-80.jpg
        return re.sub(r"-(\d+)-(\d+)\.(jpg|jpeg|png|webp)$", r"-480-80.jpg", url.split("?")[0])
    if ".wp.com/" in url:
        # WordPress-Bildserver: auf 480 Pixel Breite verkleinern
        return url.split("?")[0] + "?w=480"
    if "gamerantimages.com" in url:
        # Game Rant: Bildserver kann verkleinern
        return url.split("?")[0] + "?q=60&fit=crop&w=480&h=270&dpr=1"
    return url


def og_image(page_url):
    """Bild aus dem Kopf der Artikelseite (og:image), falls der Feed keins liefert."""
    try:
        html = fetch(page_url)[:400_000].decode("utf-8", "ignore")
    except Exception:
        return ""
    m = re.search(r'<meta[^>]+property=["\']og:image["\'][^>]+content=["\']([^"\']+)', html) or \
        re.search(r'<meta[^>]+content=["\']([^"\']+)["\'][^>]+property=["\']og:image', html)
    return html_lib.unescape(m.group(1)).strip() if m else ""


def image_ok(url):
    """Prüft, ob das Bild wirklich ladbar ist (JPEG/PNG/WebP, nicht zu groß)."""
    if not url.startswith("https://"):
        return False
    try:
        req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "image/jpeg,image/png,image/webp,*/*;q=0.5"})
        with urllib.request.urlopen(req, timeout=20) as r:
            ctype = (r.headers.get("Content-Type") or "").lower()
            data = r.read(2_500_001)
        if len(data) > 2_500_000:
            return False
        head = data[:12]
        is_img = head.startswith(b"\xff\xd8") or head.startswith(b"\x89PNG") or (head[:4] == b"RIFF" and head[8:12] == b"WEBP")
        return is_img and ("image" in ctype or ctype == "")
    except Exception:
        return False


def best_image(raw, page_url):
    """Kleine Version nehmen; wenn die nicht geht, das Original; sonst Bild der Artikelseite."""
    cands = []
    if raw:
        cands += [small_image(raw), raw]
    else:
        og = og_image(page_url)
        if og:
            cands += [small_image(og), og]
    seen = set()
    for c in cands:
        if c and c not in seen:
            seen.add(c)
            if image_ok(c):
                return c
    return ""


def site_items(name, url):
    root = ET.fromstring(fetch(url))
    out = []
    for item in root.iter("item"):
        title = (item.findtext("title") or "").strip()
        link = (item.findtext("link") or "").strip()
        if not title or not link:
            continue
        try:
            date = iso(parsedate_to_datetime(item.findtext("pubDate") or ""))
        except Exception:
            date = iso(datetime.now(timezone.utc))
        html = item.findtext("{http://purl.org/rss/1.0/modules/content/}encoded") or item.findtext("description") or ""
        out.append({
            "kind": "article", "source": name, "title": title[:160], "url": link,
            "image": best_image(rss_image(item, html), link), "date": date,
        })
        if len(out) >= PER_SITE:
            break
    return out


def host_ok(url):
    host = (urllib.parse.urlparse(url).hostname or "").lower()
    return url.startswith("https://") and any(host == h or host.endswith("." + h) for h in EMU_IMAGES)


def channel_id(handle):
    html = fetch(f"https://www.youtube.com/@{handle}").decode("utf-8", "ignore")
    m = re.search(r'<link rel="canonical" href="https://www\.youtube\.com/channel/(UC[\w-]{22})"', html)
    if not m:
        m = re.search(r'"(?:externalId|channelId)":"(UC[\w-]{22})"', html)
    return m.group(1) if m else None


def creator_items(handle, limit=PER_CREATOR):
    cid = channel_id(handle)
    if not cid:
        raise RuntimeError("Kanal nicht gefunden")
    root = ET.fromstring(fetch(f"https://www.youtube.com/feeds/videos.xml?channel_id={cid}"))
    author = root.findtext("atom:author/atom:name", default=handle, namespaces=NS)
    out = []
    for e in root.findall("atom:entry", NS):
        vid = e.findtext("yt:videoId", default="", namespaces=NS)
        title = e.findtext("atom:title", default="", namespaces=NS)
        if not vid or not title:
            continue
        if "#shorts" in title.lower():
            continue
        out.append({
            "kind": "video", "source": author, "title": title[:160],
            "url": f"https://www.youtube.com/watch?v={vid}",
            "image": f"https://i.ytimg.com/vi/{vid}/hqdefault.jpg",
            "date": e.findtext("atom:published", default="", namespaces=NS),
        })
        if len(out) >= limit:
            break
    return out


def main():
    articles, videos = [], []
    for name, url in SITES:
        try:
            items = site_items(name, url)
            articles += items
            print("site", name, len(items))
        except Exception as ex:
            print("site fail", name, ex, file=sys.stderr)
    for h in CREATORS:
        try:
            items = creator_items(h)
            videos += items
            print("creator", h, len(items))
        except Exception as ex:
            print("creator fail", h, ex, file=sys.stderr)
    emu_articles, emu_videos = [], []
    for name, url in EMU_SITES:
        try:
            items = site_items(name, url)
            for i in items:
                if not host_ok(i["image"]):
                    og = og_image(i["url"])
                    i["image"] = og if host_ok(og) and image_ok(og) else ""
            emu_articles += items
            print("emu site", name, len(items), "mit Bild", sum(1 for i in items if i["image"]))
        except Exception as ex:
            print("emu site fail", name, ex, file=sys.stderr)
    for h in EMU_CREATORS:
        try:
            items = creator_items(h, 3)
            emu_videos += items
            print("emu creator", h, len(items))
        except Exception as ex:
            print("emu creator fail", h, ex, file=sys.stderr)
    if len(articles) + len(videos) < 5:
        print("Zu wenig gefunden – alte News bleiben.", file=sys.stderr)
        return
    articles.sort(key=lambda x: x["date"], reverse=True)
    videos.sort(key=lambda x: x["date"], reverse=True)
    emu_articles.sort(key=lambda x: x["date"], reverse=True)
    emu_videos.sort(key=lambda x: x["date"], reverse=True)
    out = {
        "updated": iso(datetime.now(timezone.utc)), "videos": videos[:24], "articles": articles[:40],
        "emu_videos": emu_videos[:20], "emu_articles": emu_articles[:30],
    }
    with open("news/feed.json", "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    print("ok", len(videos), len(articles))


if __name__ == "__main__":
    main()
