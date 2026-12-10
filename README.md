# Hühnerhockey

Ein Ei, zwei Hühner und ein Hahn, der sich einmischt. Hühnerhockey ist ein eigenständiges Android-Spiel für Smartphones und Tablets im Hochformat, ab Android 8.

## Spielen

- **Gegen den Computer spielen** startet sofort und läuft ohne Netzwerk.
- **WLAN-Spiel eröffnen** zeigt die lokale Spieladresse und einen sechsstelligen Spielcode. Öffne auf dem zweiten Gerät **WLAN-Spiel beitreten** und gib beides ein. Beide Geräte müssen im selben WLAN sein. Gastnetzwerke mit Geräteisolation und reine IPv6-Netze sind für V1 ungeeignet.
- Ziehe dein Huhn in deiner unteren Hälfte. Stoße das Ei mit den Schwanzfedern, um einen stärkeren Popo-Pass zu spielen. Der Hahn kann das Ei jederzeit ablenken.
- Sieben Tore entscheiden die Partie. **Revanche** startet ein neues Spiel. **Ton an/aus** ist pro Gerät gespeichert.
- Verlassen oder Hintergrundwechsel beendet eine laufende Partie. WLAN-Partien starten nach einer Trennung über ein neues Spiel. Es gibt keine Konten, Server im Internet, Werbung oder Telemetrie. Der Spielcode dient der Zuordnung am lokalen Netzwerk, keine verschlüsselte Internetfreigabe einrichten.

[APK und Prüfsumme über GitHub Releases](https://github.com/4meinereiner/Huehnerhockey/releases)

## Entwicklung

Benötigt Java 17+, Python 3, das Android SDK mit Plattform 35 und Build Tools 35.0.0 sowie zip.

~~~sh
bash scripts/test.sh
bash scripts/build.sh
~~~

Der Host berechnet die Physik in festen 120-Hz-Schritten. TCP über IPv4 übermittelt Eingaben und Spielstände. Der Gast sieht seine eigene Hälfte ebenfalls unten. Spielfeld, Figuren, Partikel, App-Symbol und synthetische Sounds wurden für dieses Projekt erstellt. Das Repository benötigt keine zusätzlichen Android-Bibliotheken.

GitHub Actions testet den Spielkern und zwei TCP-Gegenstellen, baut die APK und prüft Paket, Version, Ausrichtung, Signatur und Prüfsumme. Dauerhafte Signierung kann über die drei dokumentierten GitHub-Secrets aktiviert werden. Ohne bereitgestellten Schlüssel wird ein temporärer Schlüssel erzeugt. Eine damit veröffentlichte APK ist installierbar, künftige anders signierte Builds können aber nicht als Update darüber installiert werden.

## Herkunft und Lizenz

Analysierter Fork: [4meinereiner/heitis-game-suite bei 2fddaf9](https://github.com/4meinereiner/heitis-game-suite/tree/2fddaf966206b6b3f50f80036b3590e686c73607). Das Original [iappyx/heitis-game-suite](https://github.com/iappyx/heitis-game-suite) stand bei der Prüfung auf demselben Commit. Heitis Game Suite ist MIT-lizenziert. Untersucht wurden das Flutter-Spiel in `lib/games/lofthockey/lofthockey_screen.dart` und die gemeinsame Netzwerkschicht in `lib/core/network.dart`. Hühnerhockey nutzt eine separat geschriebene Java-Engine, ein eigenes Binärprotokoll und Android-Canvas. Aus dem Fork befinden sich keine Code- oder Asset-Dateien in diesem Projekt. Der Fork und Hörwelt sind getrennte Projekte.

## Geräteabnahme

1. APK auf zwei Android-Geräten ab Android 8 installieren und auf beiden im gleichen WLAN öffnen.
2. Solo testen. Fingersteuerung, Banden, Popo-Pass, selbstständigen Hahn, Ton und sieben Tore prüfen.
3. WLAN-Spiel eröffnen. Mit absichtlich falschem Code beitreten, danach mit richtigem. Beide sehen ihre eigene Spielfigur unten.
4. Eine komplette WLAN-Partie spielen, Revanche auslösen und WLAN während der nächsten Partie abschalten. Beide Geräte sollen getrennt zum Menü zurückkehren beziehungsweise die Verbindung als beendet melden.
5. Die App auf schmalem Smartphone und Tablet öffnen sowie die Texteinstellung für große Schrift prüfen.

Der Automatenlauf auf dem Rechner prüft keine Touch-Latenz und keine physische Funkverbindung zwischen Smartphones.

## Verifizierter Release-Stand

- [Version 1.0.0](https://github.com/4meinereiner/Huehnerhockey/releases/tag/v1.0.0) basiert auf `bcbe467`. [Build und automatisierte Tests](https://github.com/4meinereiner/Huehnerhockey/actions/runs/48623369744)
- Paket `de.huehnerhockey`, VersionCode `1`. Signatur und Ausrichtung geprüft. SHA-256 der APK `19b961bf635db00d2736b468aeed0e9736502731c48b3bf5e9deaa3cb7c052cf`.
- Die veröffentlichte APK wurde auf Android 15 bei 720 × 1560 installiert und gestartet. Das Menü, Start und Touch-Bedienung einer Solo-Partie, Stummschaltung und Rückkehr ins Menü wurden als Starttest durchlaufen. [Testlauf und Bildnachweise](https://github.com/4meinereiner/Huehnerhockey/actions/runs/48623748055/artifacts/16445246394)
- Physik, Popo-Pass, Hahn, Torzählung, Revanche, ungültige Nachrichten und zwei TCP-Gegenstellen sind automatisiert geprüft. Das Spielen auf zwei physischen Geräten im selben WLAN steht aus.
- Die Erst-APK wurde mit einem temporären Schlüssel signiert. Vor dem Verteilen einer Folgeversion als Update muss eine dauerhafte Signierung eingerichtet werden. Für den Wechsel von Version 1.0.0 auf eine anders signierte APK ist eine Neuinstallation erforderlich.

Für eine dauerhafte Signierung akzeptiert der Build die GitHub-Secrets `HH_KEYSTORE_BASE64`, `HH_KEY_ALIAS` und `HH_KEY_PASS`. Die Schlüsseldatei gehört weder ins Repository noch in Release-Artefakte.
