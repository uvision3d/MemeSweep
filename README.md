# MemeSweep 🧹

Android-App (Ziel: Samsung Galaxy S25), die die Galerie nach Memes und unwichtigen Screenshots
durchsucht und sie nach Bestätigung in den Papierkorb verschiebt. Alles läuft **auf dem Gerät**,
es wird nichts hochgeladen.

## Stand: Phase 1 (MVP)

- Liest alle Bilder über den MediaStore (`READ_MEDIA_IMAGES`, erkennt eingeschränkten Fotozugriff)
- **Screenshots** werden über Ordner, Dateiname und exakte Displaygröße/PNG erkannt.
  Alles, was älter als 7 Tage ist, wird vorausgewählt.
- **Messenger & Downloads** (WhatsApp, Telegram, Insta, Reddit …), also da, wo die Memes landen.
  Hier ist nichts vorausgewählt.
- 🛡️ **Schutz**: Favoriten werden ausgeblendet. Bilder mit QR-, Aztec-, PDF417- oder Barcode
  (Tickets, Bordkarten) erkennt ML Kit offline, die werden nie vorausgewählt.
- Prüf-Raster: Tippen wählt ein Bild aus oder ab, langes Drücken öffnet eine Vorschau mit Begründung.
- „Behalten“ merkt sich Bilder dauerhaft, die werden nie wieder vorgeschlagen.
- Löschen läuft über `MediaStore.createTrashRequest` (Papierkorb, ca. 30 Tage wiederherstellbar),
  in Paketen von je 500 Bildern.
- Optional gibt's den Spezialzugriff „Medienverwaltung“ (`MANAGE_MEDIA`), dann kommt kein System-Popup.

## Bauen

```bash
echo "sdk.dir=/pfad/zum/android-sdk" > local.properties
./gradlew assembleRelease   # → app/build/outputs/apk/release/app-release.apk (nur arm64)
./gradlew assembleDebug     # → app/build/outputs/apk/debug/app-debug.apk
```

Die APKs sind mit `keystore/debug.keystore` signiert, einem öffentlichen Debug-Schlüssel nur für
private Builds. Damit lässt sich jede neue Version einfach drüberinstallieren.

## Roadmap

1. ✅ MVP: Heuristiken, Prüf-Raster, Papierkorb
2. ⏳ KI-Meme-Erkennung: MobileCLIP2/SigLIP2 über LiteRT plus trainierter Klassifikator
3. ⏳ Wichtig-Schutz: OCR (ML Kit Text Recognition), Keywords (Rechnung, IBAN, Boarding …), Gemini Nano
4. ⏳ Polish: Swipe-Modus, Duplikate, Hintergrund-Scan (WorkManager), Room-Cache
