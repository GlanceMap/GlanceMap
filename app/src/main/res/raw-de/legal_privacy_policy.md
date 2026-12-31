# Datenschutzerklärung für GlanceMap

Zuletzt aktualisiert: 2026-12-25

Diese Datenschutzerklärung gilt für GlanceMap einschließlich der Wear-OS-Uhr-App und der Android-Begleit-App, die unter dem Namen GlanceMap und dem Paket `com.glancemap.glancemapwearos` vertrieben werden.

Datenschutzkontakt: `Glancemap@protonmail.com`

## Zusammenfassung

GlanceMap arbeitet hauptsächlich auf deinen eigenen Geräten. Navigation, Kartendarstellung, Dateispeicherung, Einstellungen und Übertragungen zwischen Telefon und Uhr erfolgen größtenteils lokal auf diesen Geräten.

Du brauchst kein Konto, um die App zu nutzen. Wir verkaufen deine personenbezogenen Daten nicht. Wir verwenden deinen Standort oder deine Dateien nicht für Werbung.

## Welche Daten wir nutzen und warum

### 1. Standortdaten auf Uhr und Begleit-App

- Genauer oder ungefährer Standort, wenn du die Berechtigung erteilst.
- Für Live-Navigation, Kartenzentrierung, Zielführung, Ankunftszeit, Kompass-/Standortfunktionen und zugehörige GPS-Funktionen im Vordergrund.
- Bei Nutzung von Live-Tracking in der Begleit-App wird der Telefonstandort an Arkluz gesendet, um deinen Live-Track für die eingerichtete Gruppe zu veröffentlichen. Wenn du „Mit REC starten“ einschaltest, beginnt es mit jeder Aufzeichnung, die du auf dem Telefon startest, und endet mit dieser Aufzeichnung.
- Von dir gestartete Aufzeichnungen, Zielführungen und Live-Tracking-Sitzungen können den Standort weiter nutzen, wenn der Bildschirm aus oder die App nicht sichtbar ist. Währenddessen läuft ein Vordergrunddienst mit Benachrichtigung; die Standortnutzung für die Sitzung endet, wenn du sie beendest.
- Die Begleit-App kann zusätzlich den Standort im Hintergrund anfragen (`ACCESS_BACKGROUND_LOCATION`, in Android „Immer zulassen“). Sie fragt nur beim Start von Live-Tracking danach, damit deine geteilte Position auch bei geschlossener oder nicht genutzter App aktualisiert wird. Diese Berechtigung ist optional: Du kannst sie ablehnen und Live-Tracking trotzdem starten, und du kannst sie jederzeit in den Android-Einstellungen widerrufen. Die Uhren-App fordert sie nicht an.

### 2. Dateien und Nutzerinhalte

- Dateien, die du importierst, öffnest, erzeugst, speicherst, überträgst oder exportierst, darunter `.gpx`, `.map`, `.poi`, `.rd5` und Diagnosedateien.
- Für Karten, Routen, POI, Routendaten, Übertragungen zwischen Telefon und Uhr und optionale Diagnoseexporte.
- Diese Dateien können je nach Inhalt personenbezogene oder sensible Informationen enthalten.

### Aktivitäten mit Health Connect teilen

Wenn du es in Health Connect erlaubst und eine aufgezeichnete Aktivität senden möchtest, schreibt die Begleit-App folgende Angaben dieser Aktivität in Health Connect auf deinem Telefon, sofern die Aufzeichnung sie enthält: Titel, Aktivitätstyp, Zeit und Pausen, GPS-Route mit Höhe, Distanz, Höhengewinn, aktive Kalorien und Gesamtkalorien, Herzfrequenz, Geschwindigkeit, Schritt- oder Trittfrequenz und Leistung. Du kannst auch nur einige davon erlauben. GlanceMap sendet eine Aktivität, wenn du es verlangst, oder, wenn du in den Einstellungen das automatische Senden einschaltest, jede neue Aufzeichnung, sobald sie auf dem Telefon gespeichert ist. Die App liest keine Daten aus Health Connect. Andere Apps können die Daten nur lesen, wenn du es in Health Connect erlaubst; es gelten deren eigene Datenschutzerklärungen. In Health Connect kannst du den Zugriff ändern oder diese Daten löschen.

### 3. Geräte-, App- und Verbindungsdaten

- App-Version, Gerätemodell, Android-/Wear-OS-Version, Benachrichtigungsstatus, Standort-/Bluetooth-/Benachrichtigungsberechtigungen, Bluetooth-/WLAN-/Netzwerkstatus, Uhren in der Nähe, Übertragungsstatus, ausgewählte Uhrenkennungen und lokale Dateimetadaten wie Namen und Größen.
- Für Kopplung, Übertragungen, Kompatibilität, Benachrichtigungen, Fehlerdiagnose und Leistung.

### 4. Diagnose- und Absturzinformationen

- Die App kann Absturznotizen und Diagnoseprotokolle lokal auf dem Gerät speichern.
- Bei manuellem Diagnoseexport kann der Bericht Geräte- und App-Details, Protokollzeilen, Absturz-Stacktraces, Übertragungsdaten, Zeitstempel, ausgewählte Dateinamen und bei aktiver Diagnoseerfassung Standort- oder GNSS-Telemetrie enthalten.
- Die optionale Diagnoseerfassung der Begleit-App zeichnet außerdem grobe Funktionsergebnisse und Funktionsmerkmale für GPX-Import, Tourenplan, Wetter und Uhr live auf. Diese Einträge enthalten bewusst keine GPX-Texte, Routentitel und -kennungen, Koordinaten, Tournotizen, geplanten Daten/Uhrzeiten, Vorhersagewerte sowie keine aktuellen Werte für Distanz, Tempo, Höhe und Ankunftszeit.
- Diagnosen dienen der Fehlerbehebung und verlassen das Gerät nur, wenn du sie ausdrücklich sendest oder exportierst.

### 5. Einstellungen und lokale Präferenzen

- Präferenzen wie Einheiten, GPS-Intervall, Kartenoptionen, letzte Import-/Downloadparameter, Übertragungsverlauf und Themenwahl.
- Live-Tracking-Einstellungen wie Gruppenname, Teilnehmer- und Zuschauerpasswort, Teilnehmername, optionale Benachrichtigungs- und Alarm-E-Mail-Adressen, Stillstandsalarm-Intervall, Kommentarentwürfe und ausgewählte GPX-Referenz.
- Zum Speichern deiner Einrichtung und für einfachere spätere Nutzung.

## Wann Daten dein Gerät verlassen

Daten können dein Gerät in folgenden Fällen verlassen:

### 1. Vom Nutzer angeforderte Downloads von Drittanbietern

Wenn du Online-POI, Routen-, Höhen-, Kartenvorschaudaten oder Ähnliches anforderst, sendet die App die nötigen Angaben an den gewählten Anbieter, etwa den ausgewählten geografischen Bereich (Begrenzungsrahmen), Routenkachelnamen, Kartenkachelkoordinaten oder angeforderte Dateien.

Wenn du in der Begleit-App eine Onlinekarte anzeigst oder zwei davon vergleichst, fordert die App beim Anbieter dieser Karte Kartenbilder für den angezeigten Bereich an. Dieser Bereich kann deinen eigenen Standort enthalten. Die Overlays Wanderrouten, Winterrouten, Skipisten, GPS-Spuren, Parks und Reservate, Wildruhezonen und Namen funktionieren genauso, auch über einer Offlinekarte. Parks und Reservate und Wildruhezonen fragen nur die Dienste der Länder ab, die auf der Karte sichtbar sind. Die Overlays sind ausgeschaltet, bis du sie einschaltest, und fordern nach dem Ausschalten keine Bilder mehr an. Diese Anbieter erhalten weder deine Tracks noch deinen aufgezeichneten Standort.

Wenn du in der Begleit-App „Wanderwege finden“ öffnest, fragt sie Waymarked Trails nach den Wanderwegen rund um den auf der Karte angezeigten Bereich, und erneut, wenn du die Karte in ein anderes Gebiet verschiebst. Danach fragt sie Einzelheiten zu Wegen in der Liste und zu einem Weg ab, den du öffnest. Waymarked Trails erhält weder deine Tracks noch deinen aufgezeichneten Standort. Reicht dieser Bereich in die Schweiz oder nach Liechtenstein, fragt „Wanderwege finden“ auch das Geoportal des Bundes der Schweiz (`api3.geo.admin.ch`) nach den SchweizMobil-Routen des Gebiets und nach den Höhen entlang dieser Routen. Auch dieses erhält weder deine Tracks noch deinen aufgezeichneten Standort. Du kannst jede der beiden Quellen mit dem Filter „Quelle“ ausschalten.

Reicht dieser Bereich nach Bayern, bietet „Wanderwege finden“ an, die offiziellen Wanderwege Bayerns herunterzuladen. Nur wenn du zustimmst, fordert die App diese Datei bei der Bayerischen Vermessungsverwaltung (`geodaten.bayern.de`) an. Sie ist für alle gleich: Die Behörde erhält weder das Gebiet noch deine Tracks oder deinen aufgezeichneten Standort. Die Suche in den heruntergeladenen Wegen findet auf dem Telefon statt. Eine neuere Datei fordert die App nur an, wenn du es ihr sagst, und du kannst die Wege jederzeit löschen.

Bei eingeschaltetem Online-Routing sendet die Begleit-App die Punkte einer zu berechnenden Route an BRouter (`brouter.de`). Darunter kann dein aktueller Standort sein, etwa wenn eine Route dort beginnt, wo du gerade bist. „An Wege anpassen“ sendet Punkte der gewählten Aufzeichnung, etwa alle 200 Meter einen, wenn die Routingdaten für ihr Gebiet nicht auf dem Telefon sind. Online-Routing ist ausgeschaltet, bis du es einschaltest. Ist es ausgeschaltet, werden Routen auf dem Telefon berechnet.

Wenn du in der Companion-App das Overlay „Seezeichen“ einschaltest, fordert die Karte Bildkacheln mit Seezeichen für den angezeigten Bereich bei OpenSeaMap an. Das Overlay ist ausgeschaltet, bis du es einschaltest, und fordert nach dem Ausschalten keine Kacheln mehr an. Wenn du die Karte Open Waters: Seamap auswählst, werden Stil, Kacheln, Schriften und Symbole für den angezeigten Bereich bei Open Waters und VersaTiles angefordert. Keiner der Dienste erhält deine Tracks oder deinen aufgezeichneten Standort.

Wenn du auf der Karte der Begleit-App Regenradar, Blitze, Schneedecke oder Hitzepunkte einschaltest, fordert die App Radarbilder von NOAA/NWS (USA) oder EUMETNET OPERA (Europa, bereitgestellt von EUMETSAT), Blitzbilder von EUMETSAT oder Schnee- oder Hitzepunkt-Bilder von NASA GIBS an. Diese Anfragen enthalten den angezeigten Kartenausschnitt, beim europäischen Radar die Teile des Bildes, die ihn abdecken, und die Bildzeit oder den UTC-Tag, bei Schnee auch die Tage davor. Außerdem fragt die App jeden Dienst nach der Zeit seines neuesten Bildes, ohne Kartenposition. Das Regenradar sendet keine Anfragen, solange die Karte weder die USA noch Europa zeigt, und Blitze keine, solange sie weder Europa noch Afrika zeigt. Die Anfragen enden, wenn du das Overlay ausschaltest, die Karte ausblendest, zur 3D-Ansicht wechselst oder die App verlässt. Keiner der Dienste erhält deine Tracks oder deinen aufgezeichneten Standort. Die Overlays werden nicht als Offline-Download angeboten, kürzlich angezeigte Bilder können aber im Kartencache bleiben.

Wie bei üblichen Internetanfragen können Anbieter auch Standardmetadaten wie IP-Adresse, Anfragezeit, User-Agent und ähnliche Verbindungsdaten erhalten.

Wenn du in der Begleit-App Wetter anforderst, werden die gewählte Vorhersagekoordinate und gegebenenfalls die Routenhöhe an Open-Meteo gesendet. Du kannst einen GPX-Routenpunkt, einen Ort auf der Karte oder aus der Ortssuche oder deinen aktuellen Telefonstandort wählen. Der aktuelle Standort verwendet nach der Vordergrundberechtigung einen einzelnen aktuellen Standort und aktiviert weder Hintergrundverfolgung noch Aufzeichnung. Wetter wird nur angefragt, wenn du es lädst, auswählst oder aktualisierst. Die Standortabfrage endet, wenn du die Wetterseite verlässt oder die App in den Hintergrund geht. Für das Wetter auf der Karte wird ein Raster von bis zu 256 Koordinaten rund um deine geplante Aktivität oder um die Kartenmitte gesendet, wenn du es einschaltest, wenn du bei eingeschaltetem Wetter eine Aktivität öffnest, änderst, schließt oder ausblendest oder wenn du es aktualisierst. Vorhersagen werden begrenzt im privaten App-Speicher für die Offline-Nutzung abgelegt.

Bei aktivierter Online-Orts- und Adresssuche werden Ortsanfragen an Photon gesendet, auch Suchen, die von selbst starten, wenn du beim Tippen von mindestens drei Zeichen innehältst. Französische Postadressen werden zuerst bei IGN Géoplateforme (Base Adresse Nationale) gesucht, mit Photon als Rückfall. Photon erhält den eingetippten oder abgeschickten Suchtext und die Koordinaten der Kartenmitte zur Gewichtung; IGN erhält die eingetippte oder abgeschickte Adresse und Postleitzahl. Bei aktivierter Onlinesuche sendet die Begleit-App außerdem den auf etwa 100 m gerundeten Vorhersagepunkt einmal an Photon, um den neben den Koordinaten angezeigten Ort oder das Gebiet zu benennen; der Name wird mit der Vorhersage auf dem Telefon gespeichert. Bei ausgeschalteter Onlinesuche werden nur heruntergeladene POI-Dateien durchsucht. Suchtexte und Adressen stehen nicht in den Suchdiagnoseprotokollen von GlanceMap.

Die experimentelle 3D-Geländeansicht stellt lokale Höhendaten, sichtbare Tracks und den letzten Standort auf dem Gerät dar. Offlinekarten werden lokal dargestellt; bei einer Online-Rasterkarte erhält deren Anbieter Anfragen für Kacheln des angezeigten Bereichs. Sind Online-Höhendaten aktiviert und fehlen lokale Höhendaten, gehen Kachelanfragen auch an Mapterhorn (`tiles.mapterhorn.com`). Tracks und Standort werden nicht an einen 3D-Darstellungsdienst hochgeladen.

Die Bibliothek der Begleit-App zeigt für jede Online-Karte eine kleine Vorschau des Bereichs, den deine Karte gerade anzeigt; das kann auch dein eigener Standort sein. Wird eine Vorschau sichtbar und ist sie noch nicht auf dem Gerät gespeichert, fordert die App diesen Bereich beim Anbieter der Karte an, auch wenn du die Karte nie auswählst. Deckt eine regionale Karte den Bereich nicht ab, zeigt die Vorschau stattdessen die Mitte ihres eigenen Gebiets. Vorschauen werden in einem begrenzten Cache auf dem Gerät aufbewahrt.

Von der aktuellen App-Konfiguration genutzte Anbieter:

- `photon.komoot.io` (Online-Ortssuche)
- `refuges.info`
- `overpass-api.de`
- `tile.openstreetmap.org`
- `a.tile.opentopomap.org`, `tiles.openfreemap.org` (auch das Overlay Namen), `a.tile-cyclosm.openstreetmap.fr`, `server.arcgisonline.com` (Esri), `sgx.geodatenzentrum.de` (TopPlusOpen) (weltweite Onlinekarten)
- `tile.tracestrack.com`, `api.maptiler.com` (Onlinekarten, nur in dafür eingerichteten Versionen)
- `data.geopf.fr` (IGN-Karten von Frankreich und das Overlay Parks und Reservate in Frankreich, französische Postadresssuche)
- `wmts.geo.admin.ch`, `wms.geo.admin.ch` (swisstopo-Karten, Overlays Parks und Reservate und Wildruhezonen in der Schweiz)
- `www.lfu.bayern.de` (optionales Overlay Parks und Reservate in Bayern)
- `kart.miljodirektoratet.no` (optionales Overlay Parks und Reservate in Norwegen)
- `services3.arcgis.com` (optionales Overlay Wildruhezonen in Tirol; angefragt werden alle Zonen Tirols auf einmal, nicht der angezeigte Bereich)
- `mapsneu.wien.gv.at` (Österreich), `ags.cuzk.gov.cz` (Tschechien), `wmtsod1.bayernwolke.de` (Bayern), `geomap.reteunitaria.piemonte.it` (Piemont), `geoservices.buergernetz.bz.it` (Südtirol), `cache.kartverket.no` (Norwegen), `www.ign.es` (Spanien), `geoserveis.icgc.cat` (Katalonien), `cyberjapandata.gsi.go.jp` (Japan), `maps.six.nsw.gov.au` (New South Wales), `basemap.nationalmap.gov` (USA) (nationale und regionale Onlinekarten)
- `tile.waymarkedtrails.org`, `hiking.waymarkedtrails.org` (Routen-Overlays, Wanderwege finden)
- `api3.geo.admin.ch` (Wanderwege finden in der Schweiz und in Liechtenstein)
- `geodaten.bayern.de` (optionaler Download der Wanderwege Bayerns)
- `tiles.opensnowmap.org` (optionales Skipisten-Overlay)
- `gps.tile.openstreetmap.org` (optionales GPS-Spuren-Overlay)
- `tiles.mapterhorn.com` (Online-Geländeschattierung und -Höhendaten, Höhendaten-Downloads)
- `tiles.openseamap.org` (optionales Seezeichen-Overlay)
- `tiles.openwaters.io`, `tiles.versatiles.org` (Karte Open Waters: Seamap)
- `opengeo.ncep.noaa.gov` (optionales Regenradar, USA)
- `s3.r1.cloud.eumetsat.int` (optionales Regenradar, Europa)
- `view.eumetsat.int` (optionale Blitze, Europa und Afrika)
- `gibs.earthdata.nasa.gov` (optionale Schneedecke und Hitzepunkte)
- `brouter.de` (Routing-Dateien, optionales Online-Routing)
- `download.mapsforge.org`
- `arkluz.com`
- `api.open-meteo.com` (bei Wetteranfragen)

Externe Karten- oder GPX-Downloadseiten, die du aus der Begleit-App öffnest, haben eigene Datenschutzrichtlinien.

### 2. Optionales Live-Tracking über Arkluz

Beim Start von Live-Tracking in der Begleit-App werden GPS-Position, Zeitstempel, Genauigkeit, optionale Höhe und Geschwindigkeit, Akkustand, Gruppenname, Teilnehmerpasswort und -name, optionale Benachrichtigungs-/Alarm-E-Mails und Stillstandsalarm-Einstellungen an Arkluz gesendet.

Hinzugefügte GPX-Routen oder Kommentare werden ebenfalls für die Gruppe an Arkluz hochgeladen. Bei Netzwerkfehlern kann die App GPS-Punkte vorübergehend lokal puffern und später erneut senden. Arkluz soll Live-Tracks und Positionen nach 7 Tagen automatisch löschen.

### 3. Dateiübertragung zwischen Telefon und Uhr

Gewählte Dateien werden über Google-Wear-OS-Kommunikationskanäle und teilweise über eine token-geschützte lokale WLAN-HTTP-Verbindung in deinem Netzwerk zwischen Telefon und Uhr übertragen.

Wir betreiben keinen eigenen Cloud-Dienst für diese Übertragungen.

### 4. Vom Nutzer gestarteter Diagnoseexport

Beim Exportieren oder Versenden von Diagnosen werden ausgewählte Inhalte einem E-Mail-Entwurf beigefügt oder über deine gewählte App geteilt. E-Mail-Anbieter oder anderes gewähltes Ziel behandeln die Übermittlung nach eigenen Richtlinien.

### 5. Optionale Firebase-Dienste, falls in einer Release-Version eingerichtet

Die GlanceMap-Codebasis enthält einen optionalen zukünftigen Integrationsweg für Firebase Analytics und Firebase Crashlytics.

In der aktuell geprüften Konfiguration ist Firebase nicht aktiviert; GlanceMap sendet keine Analyse- oder Absturzberichte an Firebase.

Falls Firebase künftig aktiviert wird, können Google oder Firebase Analyseereignisse, Absturzdiagnosen, Geräte-/App-Metadaten und Leistungsdaten nach Googles Bedingungen und Datenschutzpraxis verarbeiten. Google-Play-Datensicherheitsformular und diese Erklärung sollten dann vor Veröffentlichung erneut geprüft werden.

## Datenweitergabe

Wir dürfen Daten nur weitergeben, soweit dies für die von dir gewählten Funktionen nötig ist:

- Mit Wear-OS-/Google-Play-services-Komponenten zur Verbindung und Datenübertragung zwischen Telefon und Uhr.
- Mit direkt genutzten Drittanbietern für Karten-, POI-, Routen- oder Gelände-Downloads und mit Open-Meteo, wenn du Wetter anforderst.
- Mit Arkluz bei optionalem Live-Tracking.
- Mit der gewählten E-Mail-/Teilen-App und deren Anbieter beim manuellen Senden von Diagnosen oder exportierten Dateien.
- Mit Firebase oder Google nur, falls Firebase in deiner installierten Version aktiviert ist.

Wir verkaufen deine personenbezogenen Daten nicht.

## Speicherung, Aufbewahrung und Löschung

- Importierte Karten, GPX-Dateien, POI-Datenbanken, Routenpakete, Einstellungen und ähnliche Daten bleiben in der Regel lokal auf deinen Geräten, bis du sie oder die App-Daten löschst oder die App deinstallierst.
- Temporäre Caches können automatisch oder über die integrierten Bereinigungsaktionen entfernt werden.
- Wettervorhersagen, einschließlich der gewählten Vorhersagekoordinate, der optionalen Routenhöhe, der Vorhersagewerte und der Abrufzeit, werden im privaten Speicher der Begleit-App aufbewahrt, damit sie offline verfügbar bleiben. Die App behält einen begrenzten Verlauf (bis zu 12 Vorhersagen pro Routengebiet und insgesamt 96), ersetzt ältere Einträge automatisch und entfernt ihn, wenn du die Daten der Begleit-App löschst oder die App deinstallierst.
- Übertragungsverlauf, letzte Download-/Importparameter und Hilfestatus können lokal bleiben, bis sie gelöscht, überschrieben oder mit den App-Daten entfernt werden.
- Live-Tracking-Gruppeneinstellungen, Passwörter, E-Mail-Einstellungen, Kommentarentwürfe, GPX-Referenz und gepufferte Positionen können lokal bleiben, bis sie gelöscht, überschrieben, gesendet, durch Abmelden, Bereinigung oder mit den App-Daten entfernt werden.
- Lokale Absturz- und Diagnosedateien können bis zum Überschreiben, Löschen oder Deinstallieren auf dem Gerät bleiben.
- Für E-Mails vorbereitete Diagnosedateien können im App-Cache bleiben, bis App, System oder du sie bereinigen.
- GlanceMap benötigt kein Konto; daher gibt es kein kontobasiertes Cloud-Profil zu löschen.

## Sicherheit

- Die App speichert Daten überwiegend im privaten App-Speicher und nutzt bei Bedarf Android-`FileProvider` für kontrollierte Dateifreigabe.
- Anfragen an externe Datenanbieter verwenden in der aktuellen Konfiguration in der Regel HTTPS.
- Live-Tracking-Anfragen an Arkluz nutzen in der Release-Konfiguration HTTPS.
- Lokale WLAN-Übertragung vom Telefon zur Uhr nutzt derzeit eine token-geschützte lokale HTTP-Verbindung in deinem Netzwerk und ist kein Ende-zu-Ende-verschlüsselter Internetspeicher.
- Keine Speicherung oder Übertragung ist vollkommen sicher; gewählte Dienste und Apps Dritter haben eigene Sicherheitspraktiken.

## Deine Wahlmöglichkeiten

Du kannst:

- Berechtigungen etwa für Standort, Benachrichtigungen und Bluetooth erteilen oder verweigern.
- Entscheiden, welche Dateien du importierst, erzeugst, überträgst oder exportierst.
- Entscheiden, ob du eine Live-Tracking-Gruppe erstellst oder ihr beitrittst, Live-Tracking startest/stoppst, GPX/Kommentare hinzufügst oder Benachrichtigungs-/Alarm-E-Mails einrichtest.
- Entscheiden, ob du Diagnoseerfassung startest oder Diagnosen per E-Mail sendest.
- Lokale Dateien, Caches und App-Daten in der App oder in Android-Einstellungen verwalten oder löschen.
- Die App deinstallieren, um lokale App-Daten auf diesem Gerät zu entfernen, vorbehaltlich üblicher Android-Regeln und anderweitig exportierter Dateien.

## Kinder

GlanceMap ist nicht als Kinder-App konzipiert.

## Änderungen dieser Erklärung

Wir können diese Datenschutzerklärung bei App-Änderungen aktualisieren. Bei wesentlichen Änderungen ändern wir das Datum „Zuletzt aktualisiert“.

## Kontakt

Datenschutzfragen oder -anfragen können gesendet werden an:

`Glancemap@protonmail.com`
