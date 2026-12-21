# WSPR für Android

[English](README.md) | **Deutsch** | [Français](README.fr.md)

**Weak Signal Propagation Reporter auf dem Android-Smartphone oder Tablet.**

Aktuelle Entwicklungsversion: **0.2.27**. Android 10 oder neuer.

**0.2.27 Beta:** CAT-Leistungsbestätigung erfordert dieselbe WSPR-dBm-Stufe und höchstens 10 % Überschreitung des Sollwerts. Eingebettetes Hamlib lehnt zu hohe vorhergesagte Einstellungen vor dem Schreiben ab und prüft den zurückgelesenen Wert. Es handelt sich um den eingestellten Sollwert, nicht um gemessene HF-Leistung. Explizit gewählte CAT-USB-Ports werden pro Modell gespeichert; beim Wiederverbinden wird ein eindeutiger Port wiederhergestellt, andernfalls den Port erneut auswählen. Hardwaretests stehen noch aus.

**0.2.26 Beta:** Das eingebettete Hamlib-Backend gibt WSPR-TX anhand der seriellen CAT-PTT-Fähigkeiten und USB/PKTUSB-Sendebereiche frei, nicht mehr anhand einer festen Modellliste. Bei neuen Modellen den CAT-USB-Port auswählen. **PTT lead time** wird pro Modell gespeichert (Standard 200 ms); der WSPR-Audiostart bleibt unverändert. Bei verspäteter PTT-Bestätigung den Vorlauf erhöhen. Die HF-Leistungsrückmeldung und USB-Audioprüfung bleiben erforderlich. Neue Kombinationen müssen praktisch getestet werden.

**0.2.25 Beta:** RX läuft beim Umschalten der Empfangsberichte weiter. Optionale WSPRnet-Uploads über Hamlib benötigen eine bestätigte USB/PKTUSB-Rückmeldung auf einer bekannten WSPR-Dialfrequenz. Im TX-Fenster stehen Tune (maximal 30 Sekunden) und Android-Medienlautstärke zur Verfügung. Die gewählte Hamlib-Leistung bleibt erhalten; ein abweichender Rücklesewert sperrt TX. Betatest läuft weiter.

**0.2.24 Beta:** Bei Neuinstallation ist CAT zunächst None. TH-D74 über Hamlib empfängt jetzt auch auf 2 m (144,489 MHz) und 70 cm (432,300 MHz), Band B, USB und ausreichend feine Abstimmschritte wählen. TH-D75: Native USB CAT (nur RX); Hamlib 4.7.2 enthält kein TH-D75-Modell. IC-7610 (Hamlib 3078): RX/TX-CAT, USB DATA, PTT-Bestätigung und HF-Leistungssteuerung mit Rückmeldung; CI-V Port A, passende Baudrate (Standard 115200), USB-Audio und deaktivierten Split wählen. Der externe Betatest bestätigte Aussendungen und RX-Audio am IC-7610; Leistungseinstellung und Empfangsmeldungen müssen erneut getestet werden.


WSPR für Android wird von **DD0UL Digital Radio Labs** entwickelt und macht ein Android-Gerät zur digitalen Signalverarbeitungs- und Steuereinheit einer Amateurfunk-WSPR-Station. WSPR-Signale erzeugen, empfangene Aussendungen dekodieren, Ausbreitungsbedingungen beobachten und kompatible Transceiver steuern – ohne separaten Desktop-Computer.

WSPR ist eine digitale Betriebsart für schwache Signale zur Untersuchung der Funkausbreitung. Stationen tauschen kompakte Nachrichten mit Rufzeichen, Locator und Sendeleistung in synchronisierten Zwei-Minuten-Zeitfenstern aus.

## Für wen ist die App gedacht?

- Funkamateure mit Interesse an Ausbreitungsbedingungen, Antennenexperimenten und QRP.
- Portable Funkstationen, die ohne Laptop auskommen möchten.
- Betreiber reiner Empfangsstationen zur Beobachtung der Ausbreitung.
- Radiohörer und Einsteiger, die WSPR vor dem Anschluss eines Funkgeräts mit der Offline-Demo kennenlernen möchten.

Das Telefon erzeugt und verarbeitet Audiosignale, sendet aber selbst keine Amateurfunk-HF. Für den realen Empfang ist ein geeigneter Empfänger erforderlich; zum Senden ein Transceiver und die entsprechende Sendeberechtigung.

## Funktionen

- WSPR-Sendebetrieb mit automatischer UTC-Zeitsteuerung, einstellbarer Audiofrequenz und Audiopegel.
- Standard- und erweiterte WSPR-Nachrichtenformate (Typ 1, 2 und 3).
- Nativer wsprd-Empfänger/Decoder, Wasserfall über etwa zwei Minuten, Eingangspegel und Fortschritt des Zeitfensters.
- Kontinuierlicher Empfang im Vordergrund zwischen Aussendungen, auch in übersprungenen TX-Zeitfenstern.
- Einzelaussendungen oder Wiederholbetrieb mit einstellbarer Sendewahrscheinlichkeit.
- Manuelle Bandwahl und Frequenzrückmeldung mit kompatiblen CAT-Geräten.
- USB CAT und Netzwerk-CAT über Hamlib rigctld; optional CAT-PTT.
- Lokale Empfangsberichte und optionaler Upload zu WSPRnet.
- Online-Empfangsberichte eigener Aussendungen über wspr.live.
- Manuelle Maidenhead-Locator-Eingabe oder standortgestützte Berechnung.
- Dauerhaft gespeicherte Stationseinstellungen, einstellbarer Wasserfall und Benutzeroberflächen auf Englisch, Deutsch und Französisch.
- Offline-Demo ohne Funkgerät oder Konto: RX- und TX-Vorschau in zehn Sekunden, eindeutig als Simulation gekennzeichnet.
- Optionale Synchronisation der HF-Leistung, automatische CAT-Verbindung und manueller Audio-/VOX-Betrieb.

## Voraussetzungen und unterstützte Hardware

Android 10 oder neuer. Für den Live-Betrieb das Empfangsaudio mit dem Telefon verbinden, zum Senden zusätzlich das Telefonaudio mit dem Sender. Je nach Funkgerät und Telefon ist dafür ein USB-Audiointerface, ein USB-OTG-Adapter oder ein geeignetes galvanisch getrenntes Audiointerface erforderlich. CAT und Audio sind logisch getrennte Verbindungen, auch wenn beide über dasselbe USB-Kabel laufen.

| Funkgerät | USB-CAT-Verbindung | Standard-Baudrate |
| --- | --- | --- |
| Yaesu FTX-1 | Seitlicher USB-C-Anschluss, Enhanced (CAT-1) | 38400 |
| Kenwood TS-480HX / SAT | COM-Port über USB-zu-RS-232-Adapter mit RTS/CTS | 9600 |
| Xiegu X6100 | DEV, CH342 SERIAL-B | 19200 |
| Kenwood TH-D74 / TH-D75 (nur RX) | Integriertes USB CDC, Band B | 9600 |
| Yaesu FT-897 / FT-897D | CAT-Adapter, 8N2 | 4800 |
| Icom IC-705 / IC-706 / MkII / MkIIG | USB CAT oder CI-V-Adapter | 19200 / 9600 |

Weitere Funkgeräte lassen sich möglicherweise im manuellen Audiobetrieb oder über einen kompatiblen Hamlib-rigctld-Server nutzen. Ein unterstütztes CAT-Profil bedeutet nicht, dass jede Audio-/PTT-Kombination getestet wurde. Der FTX-1 wurde mit USB-Audio, Frequenzrückmeldung, CAT-Tastung und WSPR-Modulation getestet.

### TH-D74 / TH-D75 direkt über USB (experimentell)

Am Funkgerät Menu 980 USB Function > COM+AF/IF Output wählen. TNC/KISS sowie unaufgeforderte serielle GPS-/APRS-Ausgaben für den Test deaktivieren. Nur Band B, VFO, USB-Demodulation, AF-Ausgabe (nicht IF/detect) und Feinabstimmung wählen; zunächst eine WSPR-Dial-Frequenz manuell einstellen. Ein Funkgerät direkt über ein Datenkabel an den Android-USB-Host anschliessen. In Settings USB CAT, das genaue Kenwood-Modell und 9600 Baud wählen und verbinden. USB-Zugriff erlauben. Den USB-Audioeingang des Funkgeräts ausdrücklich auswählen und Mikrofonzugriff erlauben. Die Frequenz von Band B wird mit CR-terminierten FO-, VM- und MD-Befehlen abgefragt; vor dem Abstimmen prüft die App die ID. Bei expliziter Bandwahl bleibt der FO-Datensatz erhalten, USB wird eingestellt und die Frequenz geprüft; bei Ablehnung manuell abstimmen. RX-Uploads erfordern die Bestätigung von VFO/USB. TX und Testton sind bei diesen Profilen deaktiviert. Kein rigctld-Server erforderlich. Hardwarevalidierung steht noch aus, einschliesslich USB-Deskriptoren und Audioformat des D75.

## Getestete Verbindungen

Die [Hardware-Testmatrix (CAT backend, Transceiver, Baud rate, Status und Remarks)](TESTED-CONNECTIONS.md) dokumentiert bisherige Praxistests und noch offene Prüfungen. Ein Modell im Hamlib-Katalog gilt nicht automatisch als getestete Verbindung. Weitere Testberichte sind willkommen. Die zentrale Tabelle wird auf Englisch geführt.

## Installation

Das Projekt stellt derzeit Entwicklungs-APKs über [GitHub Actions](https://github.com/MichaelRenner/WSPR-Android/actions/workflows/android.yml) bereit.

1. Einen erfolgreichen Workflow-Lauf für den Branch main öffnen.
2. Unter Artifacts **WSPR-Android-debug** herunterladen (gegebenenfalls ist eine GitHub-Anmeldung erforderlich).
3. ZIP entpacken und app-debug.apk auf dem Android-Gerät öffnen.
4. Bei Aufforderung die Installation aus der zum Öffnen der APK verwendeten App erlauben.

Alternativ mit ADB und aktiviertem USB-Debugging auf einem Linux-Rechner:

```sh
apkdir=$(mktemp -d)
unzip "$HOME/Downloads/WSPR-Android-debug.zip" -d "$apkdir"
adb -d install -r "$apkdir/app-debug.apk"
```

Updates erfordern kompatible Signaturschlüssel. Bei der Deinstallation gehen die Einstellungen verloren. Die Veröffentlichung über Google Play und F-Droid ist geplant, wird derzeit aber nicht als verfügbar angegeben.

## Screenshots

Original-Screenshots aus Version 0.2. Unscharfe Platzhalter sind ausdrücklich gekennzeichnet und werden nach weiteren Hardwaretests ersetzt.

| Demo RX | Demo TX | Live RX |
| --- | --- | --- |
| <img src="docs/screenshots/demo-rx.png" width="230" alt="Demo RX"> | <img src="docs/screenshots/demo-tx.png" width="230" alt="Demo TX"> | <img src="docs/screenshots/live-rx.png" width="230" alt="Live RX"> |
| Beschleunigter synthetischer Empfang und native Dekodierung | Audiovorschau und beispielhafte Empfangsberichte | Wasserfall-Einstellungen und dekodierte Stationen |

| CAT-Verbindung | Funkgeräteauswahl | Audio-Einstellungen |
| --- | --- | --- |
| <img src="docs/screenshots/settings-cat.png" width="230" alt="CAT-Verbindung"> | <img src="docs/screenshots/settings-radio.png" width="230" alt="Funkgeräteauswahl"> | <img src="docs/screenshots/coming-soon.png" width="230" alt="Platzhalter"> |
| Manuelles Audio/VOX, USB CAT und rigctld | Verfügbare Funkgeräteprofile | **Screenshot folgt in Kürze** |

| Live TX | Empfangsberichte zu Live TX | USB-Anschlussdialog |
| --- | --- | --- |
| <img src="docs/screenshots/coming-soon.png" width="230" alt="Platzhalter"> | <img src="docs/screenshots/live-tx-reports.png" width="230" alt="Empfangsberichte zu Live TX"> | <img src="docs/screenshots/usb-attachment.png" width="230" alt="Android-USB-App-Auswahl"> |
| **Screenshot folgt in Kürze** | Reale 2-m-Empfangsberichte von DL2RN in 100 km Entfernung | Android bietet WSPR für Android an: Just once oder Always |

| WSPR-Nachrichtentypen und HF-Leistung | | |
| --- | --- | --- |
| <img src="docs/screenshots/live-tx-message-types.png" width="230" alt="WSPR-Nachrichtentypen und HF-Leistung"> | | |
| Typ 1, 2, 3 und Auto; Leistungsrückmeldung und Audioton | | |

## Schnellstart: Demo ausprobieren

Neuinstallationen starten im Demo Mode. Bereits konfigurierte Stationen behalten den Live-Betrieb. RX öffnen, um ein lokal erzeugtes WSPR-Testsignal abzuspielen oder erneut abzuspielen und Wasserfall sowie dekodierte Nachricht zu betrachten. TX öffnen, um die Signalerzeugung kennenzulernen. Demo-Berichte sind Beispiele und keine realen Funkempfangsberichte.

Die RX-Demo zeigt 120 Sekunden synthetischer Eingangsdaten in einer gekennzeichneten Zehn-Sekunden-Vorschau mit anschliessender realer nativer Dekodierung. Die TX-Demo visualisiert ebenfalls ein 120-Sekunden-Zeitfenster in zehn Sekunden; ein Audioausschnitt in Originaltonhöhe wird über den normalen Android-Medienausgang abgespielt. Der Ausschnitt ist keine vollständig dekodierbare WSPR-Nachricht. Das reale WSPR-Timing bleibt unverändert. Vor der Wiedergabe Funkgeräteaudio trennen oder VOX deaktivieren. Keine CAT-Befehle, Mikrofonberechtigung, Standortdaten, Konten, Internetverbindung oder Spot-Uploads erforderlich. Ein dauerhaft sichtbarer Demo-Hinweis kennzeichnet die Simulation. In Settings zum Live-Betrieb wechseln; Privacy policy öffnet die mitgelieferte Offline-Datenschutzerklärung in der gewählten Sprache.

## Schnellstart: reale Signale empfangen

1. Empfangsaudio mit dem Android-Gerät verbinden.
2. In Settings zum Live-Betrieb wechseln und den passenden Audioeingang auswählen.
3. Den Empfänger auf eine WSPR-Dial-Frequenz in USB oder einem geeigneten USB-Datenmodus abstimmen. RIT/XIT deaktivieren.
4. Bei Aufforderung Mikrofonzugriff erlauben und RX öffnen.
5. Die App im Vordergrund lassen und ein vollständiges UTC-Zeitfenster ab einer geraden Minute plus Dekodierzeit abwarten.

Der Wasserfall zeigt empfangenes Audio; dekodierte Stationen erscheinen in der RX-Liste. Verstärkung und Schwarzpegel des Wasserfalls für gute Lesbarkeit einstellen; diese Regler verändern den Decoder-Eingang nicht. Die Geräteuhr synchron halten. Empfang ist ohne TX und ohne Online-Meldungen möglich.

## Stationskonfiguration und Sendebetrieb

In Settings Sprache, Audioeingang/-ausgang und optional die CAT-Verbindung wählen. CAT None unterstützt manuellen Audio-/VOX-Betrieb; USB und rigctld verbinden sich beim Wechsel in den Vordergrund oder bei Konfigurationsänderungen automatisch, mit Wiederholoption. Die optionale HF-Leistungssynchronisation liest beim Verbindungsaufbau den Sollwert aus und ordnet ihn dem nächstgelegenen WSPR-dBm-Wert zu; explizite Änderungen werden durch Rücklesen geprüft. Unterstützte direkte USB-Profile hierfür sind FTX-1 und TS-480; Hamlib-Unterstützung hängt vom Backend ab. Reine RX-Profile können weder senden noch die Leistung synchronisieren. In TX das zugeteilte Rufzeichen, den Maidenhead-Locator und die Sendeleistung in dBm eingeben. Das Standortkreuz hilft bei der Locator-Ermittlung; manuelle Eingabe ist ebenfalls möglich.

| HF-Leistung | WSPR-Leistung |
| --- | --- |
| 100 mW | 20 dBm |
| 1 W | 30 dBm |
| 5 W | 37 dBm |
| 10 W | 40 dBm |

WSPR-Audiofrequenz und -pegel einstellen. Mit geringem Audiopegel beginnen und saubere Modulation sowie tatsächliche HF-Ausgangsleistung prüfen. Vor dem Senden USB oder einen geeigneten USB-Datenmodus am Funkgerät wählen; den Modus auch bei CAT-Betrieb überprüfen.

Mit Start TX wird die Aussendung für das nächste technisch verfügbare UTC-Zeitfenster vorgemerkt, unabhängig von der eingestellten Wahrscheinlichkeit. Repeat aktivieren und die Sendewahrscheinlichkeit einstellen, um Sende- und Empfangsphasen abzuwechseln. Nach der ersten Aussendung werden weitere Zeitfenster anhand der eingestellten unabhängigen Wahrscheinlichkeit im Voraus ausgelost (beispielsweise 20 %, nicht fest jedes fünfte Zeitfenster). Next TX zeigt den tatsächlichen geplanten Zeitpunkt und Countdown; vor der Aktivierung zeigt Next possible TX das nächste mögliche Zeitfenster. Übersprungene Zeitfenster werden bei ihrem Beginn gezählt; RX läuft während des Wartens weiter. STOP gefolgt von START TX beginnt eine neue Sitzung mit garantiertem ersten Zeitfenster, sofern Funkgerät, Audio und Timing die üblichen Prüfungen bestehen. Der Nachrichtenmodus Auto wechselt nach abgeschlossenen Aussendungen zwischen kodierten Nachrichten. STOP bricht die geplanten Aussendungen ab und fordert den Empfangsmodus an.

WSPR-Aussendungen beginnen zu geraden UTC-Minuten und dauern etwa 111 Sekunden. Die TX- und RX-Seiten zeigen die Dial-Frequenz des Funkgeräts, sofern verfügbar. Beispielsweise entsprechen 144,489000 MHz Dial-Frequenz und ein tiefster Audioton von 1500 Hz in USB einer HF-Frequenz von 144,490500 MHz. Vor dem Senden lokale Bandpläne und Sendeberechtigungen prüfen.

## Verkabelung (Wiring)

WSPR for Android bietet verschiedene Möglichkeiten, ein Android-Gerät mit einem Transceiver zu verbinden. Die folgenden Beispiele unterscheiden die Steuerung (CAT/PTT) von der Audioübertragung für Empfang und Sendung.

### Single-cable setup – vollständige Steuerung über USB

![Single-cable setup](docs/wiring/single-cable.png)

Ein einziges USB-Datenkabel überträgt die Audiosignale für RX/TX und die CAT-Befehle einschliesslich Frequenzsteuerung und PTT, sofern das Funkgerät und das gewählte Backend diese Funktionen unterstützen. Auch die Sendeleistung kann bei entsprechender Unterstützung synchronisiert werden. Abhängig vom Smartphone, Transceiver und Kabel kann am Telefon ein OTG-Adapter notwendig sein. Dies hat sich beispielsweise beim Xiegu X6100 gezeigt.

In Settings USB CAT, das passende Funkgerätemodell bzw. Backend sowie Audioeingang und -ausgang auswählen. Den USB-Zugriff erlauben. Besonders für den Portabelbetrieb ohne Computer ist diese Variante praktisch.

### Audio + network CAT setup – Steuerung über das Netzwerk

![Audio + network CAT setup](docs/wiring/network-cat.png)

Auf einem Notebook oder einem anderen Computer läuft der zu Hamlib gehörende Dienst `rigctld`. Dort werden Funkgerätemodell, serielle Schnittstelle, Übertragungsgeschwindigkeit und PTT-Methode konfiguriert. Beispiel unter Linux:

```sh
rigctl -l
ls -l /dev/serial/by-id/
rigctld -m 3087 -r /dev/ttyACM1 -s 19200 -P RIG -T 192.168.1.50 -t 4532
```

Dies ist eine beispielhafte Konfiguration für das X6100; Modellnummer, Gerätepfad, Geschwindigkeit, PTT-Methode und lokale Serveradresse sind entsprechend anzupassen. Der Standard-TCP-Port ist 4532. In Settings **rigctld (TCP)** auswählen und den Hostnamen oder die IP-Adresse des Computers sowie den Port eintragen. Das Telefon kommuniziert über WLAN mit dem Computer, der den Transceiver über seine CAT-Schnittstelle steuert. Die Audioübertragung erfolgt direkt zwischen Telefon und Funkgerät, nicht über rigctld. Dazu sind getrennt nutzbare Audio- und Steuerschnittstellen am Funkgerät erforderlich.

Nur in einem vertrauenswürdigen lokalen Netzwerk betreiben; keine ungeschützten rigctld-Ports im Internet freigeben. Vor dem Aktivieren von CAT-PTT einen TX-Timeout am Funkgerät konfigurieren. Weitere Informationen: [Network CAT](NETWORK-CAT.md).

### Audio / VOX setup – Betrieb ohne CAT-Steuerung

![Audio / VOX setup](docs/wiring/audio-vox.png)

Auch Funkgeräte ohne geeignete CAT- oder USB-Audio-Schnittstelle lassen sich grundsätzlich verwenden. Die Audiosignale werden über einen passenden Adapter zur Mikrofonbuchse (MIC) und für den Empfang gegebenenfalls von der Lautsprecher-/Kopfhörerbuchse oder einem geeigneten DATA-/ACC-Audioanschluss geführt. Je nach Ausführung übernimmt der Adapter USB-Audiowandlung, NF-Pegel- und Impedanzanpassung sowie galvanische Trennung. Die Mikrofonbuchse allein stellt nur den Sendeweg bereit.

In Settings **None (Audio / VOX)** auswählen. Frequenz, Betriebsart und Sendeleistung werden manuell am Funkgerät eingestellt. Die Sendersteuerung kann über NF-VOX des Transceivers oder eines externen Interfaces mit audiogesteuerter PTT erfolgen, sofern unterstützt. Audio- und VOX-Pegel einstellen und vor unbeaufsichtigtem Betrieb die zuverlässige Rückkehr auf RX prüfen.

### Weitere Anschlussmöglichkeiten

Die dargestellten Szenarien sind Beispiele und nicht abschliessend. Auch Mischformen, externe Soundkarten, galvanisch getrennte Interfaces, USB-Hubs und separate PTT-Schaltungen sind denkbar. Jede Amateurfunkstation kann sehr individuell aufgebaut sein. Die optimale Anschlussvariante hängt von Funkgerät, Android-Gerät, Schnittstellen und den Anforderungen des Anwenders ab. Nicht alle Kombinationen wurden getestet.

## Funkgerätesteuerung

### Direktes USB CAT

In Settings USB CAT, das Funkgeräteprofil und die passenden seriellen Parameter auswählen, dann das USB-Datenkabel anschliessen. CAT verbindet sich nach Möglichkeit automatisch; bei Bedarf Retry CAT connection verwenden. Android-USB-Zugriff bei Aufforderung erlauben. Die angezeigte VFO-Frequenz prüfen, bevor ein WSPR-Band gewählt oder PTT aktiviert wird.

Beim FTX-1 CAT-1 RATE (normalerweise 38400 Baud) und ein Stoppbit einstellen. In Settings USB-Audioeingang und -ausgang des Funkgeräts wählen. VFO-Rückmeldung überprüfen, dann ein WSPR-Band auswählen und USB-Modus bestätigen. Optionales CAT PTT nur bei Bedarf aktivieren. Bei HF-Leistungssynchronisation den zurückgelesenen Sollwert vor dem Aktivieren von TX prüfen. Beim TS-480 wird Menü 56 verwendet (4800 Baud erfordern zwei Stoppbits); das X6100-Profil verwendet die CI-V-Adresse A4.

Bandwechsel erfolgen manuell bei deaktiviertem TX. Die App prüft die Frequenzrückmeldung und startet den Empfang nach dem Abstimmen neu. Das Audio-Routing bleibt separat konfigurierbar.

### Netzwerk-CAT mit Hamlib

In Settings rigctld (TCP) wählen, Hostname oder IP-Adresse des Linux-Servers und Port (normalerweise 4532) eingeben und verbinden. Auf dem Server Funkgerätemodell, serielles Gerät, Baudrate und PTT-Methode konfigurieren.

Hamlib auf Debian-basierten Linux-Systemen installieren:

```sh
sudo apt install libhamlib-utils python3
rigctl -l
ls -l /dev/serial/by-id/
```

Siehe [Netzwerk-CAT und Linux-Einrichtung](NETWORK-CAT.md) für die vollständige Serverkonfiguration, Guard-Proxy, PTT-Schutzmechanismen und Fehlersuche (Englisch). Netzwerk-CAT überträgt Steuerbefehle, kein Audio.

CAT PTT ist beim Start der App standardmässig ausgeschaltet. Erst nach Prüfung der Verbindung und Einrichtung eines TX-Timeouts am Funkgerät aktivieren, insbesondere im Netzwerkbetrieb. Keine ungeschützten rigctld-Ports im Internet freigeben. Bei Verbindungsverlust während des Sendens das Funkgerät vor Ort prüfen und nötigenfalls auf RX zurückschalten. App im Vordergrund lassen.

## Empfangsberichte und Internetdienste

Die TX-Seite ruft über die öffentliche wspr.live-Schnittstelle entfernte Empfangsberichte abgeschlossener Aussendungen ab. Die Berichte enthalten Empfangsstation, Locator, Frequenz, SNR und Entfernung. Berichte können mit mehreren Minuten Verzögerung eintreffen; ein leeres Ergebnis beweist nicht, dass niemand das Signal empfangen hat.

Um eigene Empfangsberichte beizutragen, **Send reception reports to WSPRnet** in Settings aktivieren. Der Upload ist standardmässig deaktiviert. Zunächst ein gültiges Empfangsrufzeichen, einen Locator und eine bekannte USB-Dial-Frequenz konfigurieren. Nur neue geeignete dekodierte Spots werden hochgeladen. Bei synthetischen oder lokalen Testsignalen den Upload deaktivieren.

Audio wird nicht hochgeladen. Online-Berichte erfordern Internetzugang. Die App kann WSPR auch ohne Internet lokal erzeugen und dekodieren.

## Datenschutz

Stations- und Audioeinstellungen werden lokal gespeichert. Standortzugriff dient auf Anforderung der Locator-Berechnung. Online-Abfragen von Empfangsberichten und optionale RX-Uploads übermitteln Stationskennungen, Zeitangaben und Empfangsdaten an die jeweiligen Dienste. WSPRnet-Berichte sind öffentlich.

**Privacy policy** in der App öffnet die mitgelieferte Datenschutzerklärung auf Englisch, Deutsch oder Französisch. Alternativ den [Quelltext der Datenschutzerklärung](docs/privacy.html) ansehen. Die öffentliche Veröffentlichung über Pages und die endgültigen Datenschutz-Kontaktdaten müssen vor der Store-Einreichung bestätigt werden.

## Aus dem Quellcode bauen

Voraussetzungen: JDK 17, Gradle 8.9, C-Compiler und Make, Android SDK Platform 35, Build-Tools 35.0.0, NDK 28.2.13676358 und CMake 3.22.1. ANDROID_HOME auf das SDK-Verzeichnis setzen.

```sh
git clone https://github.com/MichaelRenner/WSPR-Android.git
cd WSPR-Android
git submodule update --init --recursive
bash tools/build-wsprd.sh
export WSPRD_HOST="$PWD/build/wsprd-host/wsprd"
export WSPR_FIXTURE="$PWD/build/wsprd-host/wspr_fixture"
gradle testDebugUnitTest assembleDebug --warning-mode all
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions führt Unit-Tests aus und paketiert den nativen Decoder für vier Android-ABIs.

- [Build-Workflow](.github/workflows/android.yml)
- [Integration des nativen Decoders](WSPRD-INTEGRATION.md)
- [Netzwerk-CAT und Empfangsberichte](NETWORK-CAT.md)
- [Änderungsprotokoll](CHANGELOG.md)

## Projektstatus und Mitarbeit

Diese experimentelle Open-Source-App wird aktiv entwickelt. Noch nicht jedes Funkgerät, Android-Gerät oder Funkempfangsszenario wurde überprüft. Geplant sind automatischer Bandwechsel, umfangreichere Hardwaretests sowie die Vorbereitung auf Google Play und F-Droid.

Fehlerberichte, Funktionsvorschläge und Beiträge sind über [GitHub Issues](https://github.com/MichaelRenner/WSPR-Android/issues) willkommen. Bei hardwarebezogenen Meldungen bitte App-Version, Android-Version, Funkgerätemodell, Audio-/CAT-Verbindung und Schritte zur Reproduktion angeben.

## KI-gestützte Softwareentwicklung

Wesentliche Teile des anwendungsspezifischen Quellcodes von WSPR for Android wurden mithilfe künstlicher Intelligenz (OpenAI ChatGPT) generiert. Die Konzeption, die funktionalen Anforderungen, die technische Bewertung sowie die praktischen Tests erfolgen unter der Leitung von Michael Renner (DD0UL) und mit Unterstützung freiwilliger Betatester. Eingebundene Open-Source-Komponenten wie Hamlib und wsprd sind unabhängig von diesem Projekt entstanden.

## Lizenz und Referenzen

GPL-3.0-only.

- [WSJT-X-Benutzerhandbuch](https://wsjtx.github.io/wsjtx/guide-full.html)
- [WSPRnet](https://wsprnet.org/)
- [wspr.live](https://wspr.live/)
- [Hamlib-rigctld-Dokumentation](https://hamlib.sourceforge.net/html/rigctld.1.html)
- [Unabhängiger WSPR-Testsignalgenerator](https://github.com/pavel-demin/wsprd/blob/master/wsprsim_utils.c)

73 de Micha, DD0UL

## Native Hamlib-Integration (experimentell)

Das eingebettete Hamlib-USB-Backend leitet die verfügbaren WSPR-Dialfrequenzen aus den RX-Frequenzbereichen und den unterstützten Betriebsarten USB/PKTUSB des gewählten Modells ab (einschliesslich LF/MF und VHF/UHF, soweit vom implementierten Profil unterstützt). Die Auswahl erscheint nach dem Verbinden in Settings und RX. Bänder ohne passenden TX-Bereich oder TX-freigegebenes Profil werden als **Nur RX** gekennzeichnet. WSPR-TX wird gesperrt, wenn zurückgelesene Frequenz, Betriebsart und Audiooffset nicht zum TX-Bereich passen. Fehlende Bereichsdaten werden konservativ behandelt. Verwendet wird die erste belegte RX-Bereichsliste mit der zugehörigen TX-Liste; diese beschreibt die Hamlib-Standardvariante und keine lokale Sendeberechtigung oder geprüfte Hardwarefunktion. Die feste USB/PTT-Modellliste wird durch Fähigkeitsprüfungen ersetzt; die Band-B-Abstimmgrenzen des TH-D74 bleiben bestehen. Modelle mit nichtserieller CAT-Anbindung oder nicht unterstützten USB-Adaptern werden vom eingebetteten USB-Backend nicht abgedeckt. Regionale Bandgrenzen und die Gerätekonfiguration sind vom Anwender zu prüfen. Native USB CAT und externes rigctld behalten ihre bisherige Bandwahl. Bei **None (Audio / VOX)** stehen weiterhin alle manuellen WSPR-Bänder zur Verfügung; vor WSPRnet-Uploads die tatsächliche USB-Dialfrequenz auswählen. Uploads über eingebettetes Hamlib benötigen eine bestätigte USB/PKTUSB-Rückmeldung auf einer bekannten WSPR-Dialfrequenz.

Für den TH-D74 ergänzt die App den fehlenden HF-Empfangsbereich von Hamlib 4.7.2 für Band B (100 kHz–54 MHz sowie 2 m und 70 cm, nur RX). Bei RX-only-Profilen und gewählten RX-only-Hamlib-WSPR-Bändern werden TX-Einstellungen ausgeblendet. Native CAT bietet Connect/Disconnect und einen Verbindungsstatus.

Hamlib dient ausschliesslich der CAT-Steuerung von Funkgeräten. Antennenrotoren und externe Antennentuner werden nicht gesteuert. Die eigenständige Funktion des eingebauten Tuners bleibt unberührt. Die native Kompilierung und USB-Anbindung sind noch in Entwicklung; die bisherigen CAT-Treiber bleiben verfügbar.
