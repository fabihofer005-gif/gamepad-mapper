# PadMapper

Controller-Tasten auf die Touch-Steuerung von Android-Spielen legen – ohne Root, ohne USB-Debugging.

## Funktionen
- Tasten frei belegen (auch Paddles, Trigger, Stick-Richtungen), Modus Tippen / Halten / Dauerfeuer
- Linker/rechter Stick oder Steuerkreuz als Bildschirm-Joystick
- Kamera-Bereich zum Umsehen mit automatischem Neu-Ansetzen am Rand
- Pro Stick: Sensi X/Y, Kamera-Tempo, Deadzone innen/außen, Achsen umkehren
- Kurven: Linear, Exponentiell, S-Kurve, eigene Kurve (Punkte ziehen) mit Live-Vorschau
- Beschleunigung: wird schneller, je länger der Stick am Rand gehalten wird
- Zielen-Taste mit eigener Sensi (z. B. solange LT gehalten wird)
- Profile pro Spiel, werden automatisch geladen
- Tastentest: zeigt, wie Android den Controller erkennt

## APK herunterladen
Unter **Releases** (rechts auf der GitHub-Seite) liegt immer die neueste `PadMapper.apk`.
Jeder Upload in den Branch `main` baut automatisch eine neue Version.

## Einrichten am Handy
1. APK installieren (Installation aus unbekannten Quellen erlauben).
2. App öffnen → **Bedienungshilfe** einschalten.
   Android 13+: Falls „Eingeschränkte Einstellung“ erscheint → App-Info → ⋮ → „Eingeschränkte Einstellungen zulassen“.
3. **Gamepad-Tastatur** einschalten und auswählen (nur für die Sticks nötig).
4. Spiel hinzufügen, starten, auf den 🎮-Knopf tippen und Tasten platzieren.

## Selbst bauen
Mit Android Studio öffnen → *Build → Build APK(s)* oder `./gradlew assembleRelease`.
