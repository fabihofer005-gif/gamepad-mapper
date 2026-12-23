# PadDeck in Google Play eintragen

## 1. Grunddaten
- App-Name: **PadDeck: Controller Mapper**
- Standardsprache: Englisch (USA), dazu Deutsch
- App, kostenlos. Kategorie: Tools
- Datenschutzerklärung: https://github.com/fabihofer005-gif/gamepad-mapper/blob/main/docs/PRIVACY.md

## 2. Store-Eintrag Englisch
**Short description (max. 80):**
Play touch games with your controller, with a console-style launcher

**Full description:**
PadDeck turns your phone and controller into a handheld console. Place your buttons and sticks on the touch controls of a game and play with your controller. Everything else happens in a launcher made for the controller.

TOUCH MAPPING
• Buttons, triggers and both sticks, without root or a PC
• Sensitivity, dead zone and curves for every game
• Several profiles per game, button combos and a mouse mode for menus
• Quick menu in the game: edit your mapping, volume, brightness, performance overlay

CONSOLE-STYLE LAUNCHER
• Use everything with the controller or by touch
• Playtime, trophies, themes and battery use per game
• Game catalog with trailers, news and what's new for your games
• Controller keyboard with offline word suggestions

EMULATOR LIBRARY
• Sorts your own ROMs by console and opens them in the emulator you installed
• No games or BIOS files included

TWITCH AND MUSIC
• See who is live, watch in a small window while you play, or stream your own game
• Control your music from the launcher and in the game

ACCESSIBILITY SERVICE
PadDeck uses Android's AccessibilityService API to turn the buttons and sticks of your controller into touches in games, to notice which game is open and to take a screenshot when you ask for one. This only happens after you agree. The data stays on your device and is not collected or shared. PadDeck doesn't read the content of other apps.

GOOD TO KNOW
• Some online games don't allow touch mapping. Check the rules of your game.
• No ads, no tracking.
• Open source (GPL-3.0), based on Key Mapper: https://github.com/fabihofer005-gif/gamepad-mapper

## 3. Store-Eintrag Deutsch
**Kurzbeschreibung (max. 80):**
Touch-Spiele mit dem Controller spielen, mit Oberfläche wie auf der Konsole

**Vollständige Beschreibung:**
PadDeck macht aus Handy und Controller eine Handheld-Konsole. Lege deine Tasten und Sticks auf die Touch-Steuerung eines Spiels und spiele mit dem Controller. Alles andere läuft in einer Oberfläche, die für den Controller gemacht ist.

BELEGUNG
• Tasten, Trigger und beide Sticks, ohne Root oder PC
• Empfindlichkeit, Deadzone und Kurven für jedes Spiel
• Mehrere Profile pro Spiel, Tastenkombis und ein Mausmodus für Menüs
• Schnellmenü im Spiel: Belegung ändern, Lautstärke, Helligkeit, Leistungsanzeige

OBERFLÄCHE WIE AUF DER KONSOLE
• Alles geht mit dem Controller oder per Touch
• Spielzeit, Trophäen, Themes und Akkuverbrauch pro Spiel
• Spielekatalog mit Trailern, News und Neuigkeiten zu deinen Spielen
• Controller-Tastatur mit Wortvorschlägen ohne Internet

EMULATOR-BIBLIOTHEK
• Sortiert deine eigenen ROMs nach Konsole und öffnet sie im installierten Emulator
• Spiele oder BIOS-Dateien sind nicht dabei

TWITCH UND MUSIK
• Sehen, wer live ist, beim Spielen in einem kleinen Fenster zuschauen oder selbst streamen
• Musik in der Oberfläche und im Spiel steuern

BEDIENUNGSHILFE
PadDeck nutzt Androids AccessibilityService API, um Tasten und Sticks deines Controllers in Berührungen in Spielen umzuwandeln, das offene Spiel zu erkennen und auf Wunsch ein Bildschirmfoto zu machen. Das passiert erst, nachdem du zugestimmt hast. Die Daten bleiben auf deinem Gerät und werden nicht gesammelt oder geteilt. Inhalte anderer Apps liest PadDeck nicht.

GUT ZU WISSEN
• Manche Online-Spiele erlauben Touch-Mapping nicht. Prüfe die Regeln deines Spiels.
• Keine Werbung, kein Tracking.
• Open Source (GPL-3.0), basiert auf Key Mapper: https://github.com/fabihofer005-gif/gamepad-mapper

## 4. Erklärung zur Bedienungshilfe (Accessibility declaration)
- Zweck: **App functionality**
- Is it an accessibility tool? **No**
- Collects or shares personal data through the API? **No** (stays on the device)

> PadDeck lets users play touch-only games with a physical game controller. The accessibility service receives the controller's buttons and sticks and performs the touches that the user placed on the screen in the mapping editor. It also detects which app is in the foreground to load the mapping for that game and count playtime, and takes a screenshot when the user asks for one. Every action follows directly from the user's own controller input and mapping. The app does not plan or start actions by itself, does not read window content and does not collect or share any of this data. Android offers no narrower API for creating touches in other apps.

## 5. Video für die Bedienungshilfe (1 bis 2 Minuten, bei YouTube „nicht gelistet“)
App vorher neu installieren, Sprache Englisch. Bildschirm aufnehmen.
1. PadDeck öffnen, „Welcome“ weiterdrücken
2. „Open settings“ tippen: Die Zustimmungs-Seite kommt. Langsam ganz nach unten scrollen
3. **Decline** tippen: zurück in PadDeck
4. Nochmal „Open settings“, jetzt **Agree** tippen
5. In den Android-Einstellungen PadDeck einschalten
6. Zurück, ein Spiel öffnen und mit dem Controller spielen. Das Handy dabei am besten mit einem zweiten filmen, damit man den Controller sieht

## 6. Vordergrunddienste (Foreground services)
- **Media projection:** User starts a live stream of their own game to their own Twitch channel. Android asks for permission every time, a notification is shown, the user stops it at any time.
- **Microphone:** Optional voice during that live stream. Can be muted in the quick menu.
Dafür verlangt Google eventuell je ein kurzes Video: Stream starten, zeigen, beenden.

## 7. Datensicherheit (Data safety)
Nach unserem Stand: keine Daten werden an uns gesendet. Beim Ausfüllen beachten:
- Beim Streamen gehen Ton und Bild auf Wunsch des Nutzers an Twitch
- Paketnamen der Spiele werden bei Google Play abgefragt
- Verschlüsselte Übertragung: ja. Werbung: nein

## 8. Weitere Angaben
- Zielgruppe: ab 18 oder ab 16, nicht für Kinder
- Enthält Werbung: nein
- Hinweis für die Prüfer: „A physical or Bluetooth game controller is needed to test the mapping. No login is required.“
