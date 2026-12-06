# PadMapper

Controller-Tasten auf die Touch-Steuerung von Android-Spielen legen.

**PadMapper basiert auf [Key Mapper](https://github.com/keymapperorg/KeyMapper)** von sds100 und
den Key-Mapper-Mitwirkenden. Key Mapper steht unter der GNU General Public License v3 –
PadMapper ebenfalls (siehe `LICENSE.md`). Änderungen gegenüber dem Original:

- App-Name „PadMapper“, eigene App-ID (`at.osirislabs.padmapper.km`), eigener Signaturschlüssel
- Eigener Bauauftrag für GitHub Actions (`.github/workflows/build.yml`)
- Gamepad-Modus (`base/src/main/java/io/github/sds100/keymapper/base/padmapper/`):
  Schwebeknopf in Spielen, Editor über dem Spiel, Tasten und Sticks (Joystick/Kamera)
  auf die Touch-Steuerung legen. Eingehängt in `BaseAccessibilityService` und
  `BaseAccessibilityServiceController`.

Die frühere, eigenständige PadMapper-Version liegt im Zweig `padmapper-v1`.

## APK herunterladen
Unter **Releases** liegt immer die neueste `PadMapper.apk`.
