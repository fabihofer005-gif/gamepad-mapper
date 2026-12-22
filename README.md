# PadDeck

**A console-style launcher and touch mapper for Android – play any mobile game with a controller.**

PadDeck turns your phone + controller (Razer Kishi, Backbone, GameSir, any Bluetooth or USB gamepad) into something that feels like a real handheld: a console-style home screen, a store with trailers, an emulator library, trophies – and, most importantly, controller support for games that only have touch controls.

*PadDeck was called PadMapper until December 2026. Same app, same updates.*

**Languages:** English (default) and German – switch in the settings.

> **Beta.** So far PadDeck has only been tested on a Samsung Galaxy Fold with a Razer Kishi V3. Feedback from other phones and controllers is very welcome – see [Report a bug](#feedback).

<p align="center">
  <img src="docs/screenshots/games.jpg" width="49%" alt="Games">
  <img src="docs/screenshots/game-card.jpg" width="49%" alt="Game card in the store">
</p>
<p align="center">
  <img src="docs/screenshots/quick-menu.jpg" width="49%" alt="Quick menu in game">
  <img src="docs/screenshots/go-live.jpg" width="49%" alt="Go live on Twitch">
</p>
<p align="center">
  <img src="docs/screenshots/music.jpg" width="32%" alt="Music and playlists">
  <img src="docs/screenshots/twitch.jpg" width="32%" alt="Twitch">
  <img src="docs/screenshots/store.jpg" width="32%" alt="Store">
</p>
<p align="center">
  <img src="docs/screenshots/news.jpg" width="32%" alt="News">
  <img src="docs/screenshots/controller.jpg" width="32%" alt="Controller settings">
  <img src="docs/screenshots/settings.jpg" width="32%" alt="Settings">
</p>
<p align="center">
  <img src="docs/screenshots/start.jpg" width="32%" alt="Start screen">
  <img src="docs/screenshots/game-options.jpg" width="32%" alt="Options per game">
  <img src="docs/screenshots/bell.jpg" width="32%" alt="News and updates">
</p>

## Features

**Touch mapping**
- Map buttons, triggers and both sticks to the on-screen controls of any game – no root, no PC, no Shizuku
- Left stick as a movement joystick, right stick as camera, with dead zone, curves and sensitivity per game (X/Y separately)
- Up to 10 simultaneous touches, button modes (normal, hold 0.5 s, MOBA-style)
- Several profiles per game, copy profiles, mouse mode (press L3 + R3)
- Works on Android 14+ without an extra keyboard; older versions use the included PadDeck keyboard

**In-game quick menu** (Home button on the controller or the floating 🎮 button)
- Mapping editor on top of the game, profile switch, volume, brightness, performance overlay, screenshots, quick switch between recent games
- Your own menu button or combo (e.g. Select + X) for the app menu and the in-game menu
- Discord button: jump straight into your voice channel
- Battery and temperature warnings

**Console-style launcher**
- Big game art backgrounds, smooth animations, controller navigation everywhere (L1/R1 tabs, L2/R2 sections)
- Game hub per game: playtime, sessions, last 14 days, what's new, news
- Control center, trophies, screenshot gallery, standby clock while charging
- Music control for Spotify, YouTube Music and others – in the launcher, the control center and in game; save playlists as tiles via "Share" (no login) or sign in to Spotify with your own Client ID (Premium)
- Device overview: battery, temperature, memory, storage and battery use per game
- Ambient menu music, start sound, rumble feedback
- Themes (Neon, Retro, Minimal, Forest, Sunset) with matching sounds and music, your own icon and background per game
- Controller keyboard for every app: type with both sticks and L2/R2, with word suggestions (English and German, fully offline)
- Search across games, store, ROMs and settings; "What should I play?"; monthly recap to share
- Battery time per game learned from your own sessions, summary after playing, clean-up list by storage
- Adapts to any screen size, from phones to foldables and tablets

**Store & news**
- Curated catalog of controller-friendly games by category (updated daily), trailers and game cards with screenshots
- "What's new" from the Play Store for your games, gaming news and creator videos
- Twitch: connect your account, see which streamers you follow are live and watch streams (with chat), clips and past streams, or search for channels inside PadDeck
- Watch a Twitch stream in a small movable window while you play, or just listen
- Go live: stream your game to your own Twitch channel from the quick menu (with an invisible test run)

**Emulator library**
- Point PadDeck at your ROM folder: games are sorted by console, get cover art and launch directly in the right emulator (RetroArch, DuckStation, PPSSPP, Dolphin, NetherSX2, melonDS, Azahar and more)
- PadDeck does **not** include or download any games or BIOS files – use backups of games you own

## Install

1. Download the latest `PadDeck.apk` from [Releases](../../releases/latest)
2. Install it (allow installing from your browser/file manager if Android asks)
3. Open PadDeck – the setup walks you through enabling the accessibility service

Updates show up in the app (bell icon) as soon as a new release is out and install right from there.

**Stable or test:** [Latest](../../releases/latest) is the stable version. Newer builds marked *Pre-release* are test versions with the newest features – to get them in the app, turn on *Settings → Other → Test versions*.

**Android 13+:** If the accessibility switch is greyed out ("restricted setting"), open *App info → ⋮ → Allow restricted settings* first. The setup screen has a button for this.

## Why the accessibility service?

Android only lets apps create touches on screen through an accessibility service. PadDeck uses it to

- turn controller input into touches in the game you are playing,
- read controller buttons and sticks,
- notice which app is in the foreground (so the right profile loads),
- take screenshots when you ask for one,
- switch to the controller keyboard when a controller is connected (if you enabled it).

PadDeck does **not** read the content of other apps' screens, does not store or send what you type (also not with the controller keyboard), and has no ads, analytics or tracking. Notification access is optional and only used to see which music is playing: all notification types are switched off for PadDeck, so it receives none (Android 12+). Network access is limited to an allowlist (game catalog, news, Play Store info, update check, link previews for playlists you save, and Twitch or Spotify if you connect them; both sign-ins stay on your device).

## Fair play

Touch mapping can be against the terms of service of some online games, and games with anti-cheat may detect it. Check the rules of the games you play – **use PadDeck at your own risk**. PadDeck only turns your controller input into touches; it does not read game memory, automate gameplay or give any aim assistance.

## Feedback

Found a bug or tested PadDeck on another device? Open an [issue](../../issues/new/choose) – or use *Settings → Help & bug reports → Report a bug* in the app, which fills in your phone model, Android version and controller for you.

## Credits & license

PadDeck is based on **[Key Mapper](https://github.com/keymapperorg/KeyMapper)** by sds100 and contributors, licensed under the GNU General Public License v3. PadDeck is licensed under GPL-3.0 as well – see [`LICENSE.md`](LICENSE.md).

Word suggestions of the controller keyboard use frequencies from [wordfreq](https://github.com/rspeer/wordfreq) (CC BY-SA 4.0) and spelling from igerman98 (GPL) and Hunspell en_US.

Streaming uses [RootEncoder](https://github.com/pedroSG94/RootEncoder) by pedroSG94 (Apache License 2.0).

PadDeck was developed with a lot of help from AI (Claude by Anthropic).

Game names, icons, artwork and trailers belong to their respective owners and are loaded from public sources (Google Play, YouTube) at runtime. PadDeck is not affiliated with Sony, Microsoft, Razer, Google or any game publisher.

---

### Deutsch (kurz)

PadDeck macht aus Handy und Controller einen Handheld (Englisch als Standard, Deutsch in den Einstellungen wählbar): Konsolen-Oberfläche, Store mit Trailern, Emulator-Bibliothek, Trophäen – und Controller-Steuerung für Spiele, die nur Touch haben. Ohne Root, ohne PC. **Beta**, bisher nur auf Galaxy Fold mit Razer Kishi V3 getestet. Download unter [Releases](../../releases/latest), Fehler bitte als [Issue](../../issues/new/choose) melden.
