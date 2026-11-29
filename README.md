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

## Meme-KI (seit 0.2.0)

- Der Bild-Encoder von Apples **MobileCLIP-S0** (ONNX, fp32, 45 MB; Quelle: `Xenova/mobileclip_s0`)
  läuft über ONNX Runtime auf der CPU.
- Zero-Shot: Das Bild-Embedding wird mit 22 vorab berechneten Text-Prompts verglichen
  (8 Meme-, 14 Nicht-Meme-Prompts, siehe `assets/prompts.json`). Die Meme-Wahrscheinlichkeit
  ist die Softmax-Summe über die Meme-Prompts.
- Ab 50 % landet ein Bild unter „Memes“, ab 80 % ist es vorausgewählt.
- Vorverarbeitung: längste Seite auf 256 px, schwarzer Rand zum Quadrat. Es wird nicht
  zugeschnitten, damit der Meme-Text oben und unten erhalten bleibt.
- Testset aus 40 Memes, 24 Fotos und 8 Rechnungen bei Schwelle 0,7: 37/40 Memes erkannt,
  0 Fehlalarme. Das quantisierte int8-Modell war unbrauchbar.
- Lizenz: Für das Modell gelten Apples Bedingungen (`assets/MOBILECLIP_LICENSE.txt`).
  Für private Nutzung ok, vor einer Veröffentlichung prüfen.

## Roadmap

1. ✅ MVP: Heuristiken, Prüf-Raster, Papierkorb
2. ✅ KI-Meme-Erkennung (Zero-Shot), ⏳ später ein trainierter Klassifikator auf den Embeddings
3. ⏳ Wichtig-Schutz: OCR (ML Kit Text Recognition), Keywords (Rechnung, IBAN, Boarding …), Gemini Nano
4. ⏳ Polish: Swipe-Modus, Duplikate, Hintergrund-Scan (WorkManager), Room-Cache
