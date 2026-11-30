# Kash 💸 – Keep or Trash

*(bis 0.12 hieß die App „MemeSweep“; Paketname `com.uvision3d.memesweep` und Repo bleiben gleich, damit Updates weiter funktionieren)*

Android-App (Ziel: Samsung Galaxy S25), die **unnütze Bilder (Trash)** in der Galerie findet und sie nach
Bestätigung in den Papierkorb verschiebt. Was unnütz ist, bestimmst du selbst: über Kategorien
und über dein Training. Alles läuft **auf dem Gerät**, es wird nichts hochgeladen.

## Design (seit 0.13.0): „Fresh Teal“

Teal `#1DB385` als Marke, Verlauf im Kopfbereich, weiße Karten mit weichem Schatten, Rot nur für Trash,
Schrift Nunito Sans (SIL OFL, `assets/NUNITO_SANS_OFL.txt`), Tab-Leiste nur mit Icons (`ui/KashIcons.kt`).
App-Icon als Vektor (`res/drawable/ic_launcher_*.xml`), Logo mit Schriftzug in `res/drawable-nodpi/kash_logo.webp`.

## Konzept (seit 0.8.0): der Kash Score

Jedes Bild bekommt einen Score zwischen 0 und 1 (in der App als **Kash Score 0–99** angezeigt; intern „Unnütz-Score“). Die Startseite zeigt alle unnützen Bilder
in einer Liste, sortiert nach diesem Score und jeweils mit Begründung.

1. **Kategorien** (`Classifier.memberships` + `Groups`): Jedes Bild gehört zu 0 bis n Kategorien,
   jeweils mit einer Unnütz-Sicherheit. Beispiele: alter Screenshot 0,85; fast identische Kopie
   0,95; Meme gleich Meme-Score, ohne Text höchstens 0,6; Inhalts-Klassen gleich
   Zero-Shot-Wahrscheinlichkeit; das ⭐-beste Bild einer Gruppe 0.
2. **Angehakte Kategorien** (`JunkPrefs`): Die Basis ist die höchste Sicherheit unter den
   Kategorien, die du als unnütz angehakt hast. Memes sind nur eine davon.
3. **Persönliches Modell** (`PersonalModel`, logistische Regression auf den MobileCLIP-Embeddings):
   Es wird mit der Basis gemischt (Gewicht einstellbar) und schlägt ab einer eigenen Schwelle auch
   Bilder außerhalb der angehakten Kategorien vor.
4. **Trainingsdaten** (`TrainingStore`, mit gespeichertem Embedding, damit auch gelöschte Bilder
   weiter zählen) kommen aus dem Trainings-Modus („unnütz/behalten“), aus der Vorschau und
   **automatisch** aus jeder Löschung (unnütz) und jedem „Behalten“ (wichtig).
5. **Vorauswahl** nur in der Unnütz-Liste: ab der Vorauswahl-Schwelle (Standard 85 %), nie bei
   Schutz-Gründen (QR-Code, Ausweis, Kind) und bei Kamerafotos nur, wenn das erlaubt ist.

`rebuild()` (Sekunden) ordnet Kategorien zu und trainiert das Modell. `computeJunk()`
(Millisekunden) berechnet die Scores neu, so wirkt jedes Häkchen sofort.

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
- Ab 50 % landet ein Bild unter „Memes“. Vorausgewählt wird es ab 80 % und nur, wenn ML Kit
  Text darauf erkennt (mindestens 12 Buchstaben oder Ziffern). Seit 0.3.0 gibt es zusätzliche
  Personen-Prompts („a selfie of a person making a funny face“ …). Vorher wurden Fotos von
  Leuten mit lustigem Gesicht zu 88–97 % als Meme erkannt, jetzt nur noch zu 1–66 %.
- Vorverarbeitung: längste Seite auf 256 px, schwarzer Rand zum Quadrat. Es wird nicht
  zugeschnitten, damit der Meme-Text oben und unten erhalten bleibt.
- Testset aus 40 Memes, 24 Fotos und 8 Rechnungen bei Schwelle 0,7: 37/40 Memes erkannt,
  0 Fehlalarme. Das quantisierte int8-Modell war unbrauchbar.
- Lizenz: Für das Modell gelten Apples Bedingungen (`assets/MOBILECLIP_LICENSE.txt`).
  Für private Nutzung ok, vor einer Veröffentlichung prüfen.

## Seit 0.3.0

- Der Scan läuft als WorkManager-Job mit Vordergrund-Benachrichtigung (`mediaProcessing`, bzw.
  `dataSync` vor Android 15) und arbeitet auch bei geschlossener App oder ausgeschaltetem Display weiter.
- Ordner lassen sich ausschließen: über das Menü oder direkt aus der Vorschau
  („📁 Ordner ignorieren“). Unterordner sind mit eingeschlossen.
- In der Vorschau kann man einzelne Bilder mit „🤝 Behalten“ markieren.

## Seit 0.4.0: Inhalt, Training, Feinjustierung

- **Fingerabdrücke**: Jedes Bild bekommt ein MobileCLIP-Embedding (512-dim, float16, ca. 1 KB),
  gespeichert in `embeddings_v1.bin`. Kategorien, Schwellen und Training werden daraus in
  Sekunden neu berechnet, ohne die Bilder neu zu scannen. Seit dieser Version werden auch
  Kamerafotos analysiert (für die Inhalts-Kategorien), aber nie zum Aufräumen vorgeschlagen.
- **Nach Inhalt**: Personen, Natur, Essen & Trinken, Autos & Fahrzeuge und Sonstiges, per
  Zero-Shot (`assets/content_prompts.*`). Hier ist nie etwas vorausgewählt.
- **Meme-Training** in der App: Die App zeigt die Bilder, bei denen die KI am unsichersten ist,
  du antwortest mit „Meme“ oder „kein Meme“. Daraus wird eine logistische Regression auf den
  Embeddings trainiert (auf dem Handy, Klassen ausbalanciert). Ab 5 Beispielen je Sorte wird sie
  mit der Zero-Shot-KI gemischt. Im Testset waren das bei 5 bzw. 20 Beispielen je Sorte 89 % bzw.
  92 % Genauigkeit. Antworten zu einzelnen Bildern gelten immer direkt (1 oder 0). Korrigieren
  geht auch direkt aus der Vorschau.
- **Feinjustieren**: Meme-Schwelle, Vorauswahl-Schwelle, Mindestmenge an Text und Gewicht des
  eigenen Trainings lassen sich per Schieberegler einstellen und wirken sofort.

## Roadmap

1. ✅ MVP: Heuristiken, Prüf-Raster, Papierkorb
2. ✅ KI: Zero-Shot für Memes und Inhalte, Fingerabdrücke, Hintergrund-Scan
3. ✅ Duplikate & Serien, Speicherfresser, Selbst-Update
4. ✅ 0.8.0: Unnütz-Score mit persönlichem Modell, das beim Benutzen mitlernt
5. ⏳ Gesichtserkennung: bestimmte Personen schützen oder finden, „Augen zu“
6. ⏳ Wichtig-Schutz per OCR-Keywords (Rechnung, IBAN, Boarding …)
