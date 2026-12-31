# Informativa sulla privacy di GlanceMap

Ultimo aggiornamento: 2026-12-25

Questa informativa si applica a GlanceMap, comprese l'app Wear OS per l'orologio e l'app companion Android, distribuite con il nome GlanceMap e il pacchetto `com.glancemap.glancemapwearos`.

Contatto privacy: `Glancemap@protonmail.com`

## Riepilogo

GlanceMap è progettato per funzionare principalmente sui tuoi dispositivi. Navigazione, visualizzazione mappe, archiviazione, impostazioni e trasferimenti telefono/orologio avvengono per lo più localmente sui due dispositivi.

Non richiediamo un account per usare l'app. Non vendiamo i tuoi dati personali. Non usiamo posizione o file per la pubblicità.

## Dati a cui accediamo e perché

### 1. Dati posizione sull'orologio e nell'app companion

- Posizione precisa o approssimativa, se concedi il permesso.
- Usata per navigazione in tempo reale, centratura mappa, guida percorsi, arrivo stimato, funzioni bussola/posizione e relative funzioni GPS in primo piano.
- Se scegli Tracciamento live nell'app companion, la posizione del telefono viene inviata ad Arkluz per pubblicare la traccia in tempo reale per il gruppo configurato. Se attivi "Avvia con REC", parte con ogni registrazione che avvii sul telefono e si ferma quando quella registrazione termina.
- Le registrazioni, la guida percorsi e le sessioni di Tracciamento live che avvii possono continuare a usare la posizione con lo schermo spento o l'app non visibile. In quel periodo è attivo un servizio in primo piano con una notifica, e l'uso della posizione per la sessione termina quando la concludi.
- L'app companion può anche chiedere la posizione in background (`ACCESS_BACKGROUND_LOCATION`, indicata da Android come "Consenti sempre"). La chiede solo quando avvii Tracciamento live, così la posizione condivisa continua ad aggiornarsi anche quando l'app è chiusa o non in uso. Questo permesso è facoltativo: puoi rifiutarlo e avviare comunque Tracciamento live, e puoi revocarlo in qualsiasi momento nelle impostazioni Android. L'app dell'orologio non lo richiede.

### 2. File e contenuti dell'utente

- File che scegli di importare, aprire, generare, conservare, trasferire o esportare, compresi `.gpx`, `.map`, `.poi`, `.rd5` e file diagnostici.
- Usati per mostrare mappe, percorsi, punti d'interesse e dati percorsi, trasferimenti telefono/orologio ed esportazioni diagnostiche opzionali.
- Questi file possono contenere informazioni personali o sensibili a seconda di ciò che inserisci.

### Condivisione delle attività con Health Connect

Se lo consenti in Health Connect e scegli di inviare un’attività registrata, l’app companion scrive in Health Connect, sul tuo telefono, questi dati dell’attività quando la registrazione li contiene: titolo, tipo di attività, tempo e pause, percorso GPS con altitudine, distanza, dislivello positivo, calorie attive e totali, frequenza cardiaca, velocità, cadenza e potenza. Puoi consentirne solo alcuni. GlanceMap invia un’attività quando lo chiedi oppure, se attivi l’invio automatico nelle impostazioni, ogni nuova registrazione appena viene salvata sul telefono. Non legge i dati di Health Connect. Altre app possono leggere questi dati solo se lo consenti in Health Connect; si applicano le loro informative sulla privacy. Puoi modificare l’accesso o eliminare questi dati in Health Connect.

### 3. Informazioni su dispositivo, app e connessione

- Versione app, modello dispositivo, versione Android/Wear OS, stato notifiche e permessi posizione/Bluetooth/notifiche, stato Bluetooth/Wi-Fi/rete, orologi vicini, stato trasferimenti, identificativi degli orologi selezionati e metadati locali come nomi e dimensioni dei file.
- Usata per associazione, trasferimenti, compatibilità, notifiche, debug e prestazioni.

### 4. Diagnostica e informazioni sugli arresti anomali

- L'app può conservare note sugli arresti anomali e log diagnostici localmente sul dispositivo.
- Se esporti manualmente la diagnostica, il rapporto può includere dettagli di dispositivo e app, righe di log, tracce degli arresti, trasferimenti, date e ore, nomi dei file selezionati e, se l'acquisizione diagnostica è attiva, telemetria posizione o GNSS.
- L'acquisizione diagnostica opzionale dell'app companion registra anche esiti generali e indicatori di funzionalità per importazione GPX, Piano di viaggio, meteo e Orologio in diretta. Queste voci escludono deliberatamente testo GPX, titoli e identificativi dei percorsi, coordinate, note di viaggio, date e orari pianificati, valori delle previsioni e valori in tempo reale di distanza, ritmo, quota e arrivo stimato.
- La diagnostica serve a risolvere problemi e viene condivisa fuori dal dispositivo solo quando scegli esplicitamente di inviarla o esportarla.

### 5. Impostazioni e preferenze locali

- Preferenze come unità, intervallo GPS, opzioni mappa, ultimi parametri d'importazione o download, cronologia trasferimenti e temi scelti.
- Impostazioni Tracciamento live come nome gruppo, password partecipante e spettatore, nome partecipante, email opzionali per notifiche e allarmi, intervallo allarme assenza di movimento, bozze commenti e riferimento GPX selezionato.
- Usate per ricordare la configurazione e facilitare gli avvii successivi.

## Quando i dati lasciano il dispositivo

I dati possono lasciare il dispositivo nei casi seguenti:

### 1. Download richiesti dall'utente da fornitori esterni

Quando richiedi POI, percorsi, altimetria, anteprime mappa o dati simili online, l'app invia al fornitore scelto quanto necessario, come l'area geografica selezionata (riquadro), nomi delle tessere percorsi, coordinate delle tessere mappa o file richiesti.

Quando mostri una mappa online nell'app companion, o ne confronti due, l'app richiede al fornitore di quella mappa le immagini dell'area visualizzata. Quest'area può includere la tua posizione. Le sovrapposizioni Escursionismo, Percorsi invernali, Piste da sci, Tracce GPS, Parchi e riserve, Zone di quiete e Nomi funzionano allo stesso modo, anche sopra una mappa offline. Parchi e riserve e Zone di quiete interrogano solo i servizi dei paesi visibili sulla mappa. Le sovrapposizioni sono disattivate finché non le attivi e smettono di richiedere immagini quando le disattivi. Questi fornitori non ricevono le tue tracce né la tua posizione registrata.

Quando apri Trova sentieri nell'app companion, questa chiede a Waymarked Trails i sentieri escursionistici intorno all'area mostrata sulla mappa, e di nuovo quando sposti la mappa in un'altra area. Chiede poi i dettagli di sentieri dell'elenco e del sentiero che apri. Waymarked Trails non riceve le tue tracce né la tua posizione registrata. Quando quell'area raggiunge la Svizzera o il Liechtenstein, Trova sentieri chiede anche al geoportale federale svizzero (`api3.geo.admin.ch`) i percorsi SvizzeraMobile dell'area e le quote lungo quei percorsi. Nemmeno questo riceve le tue tracce o la tua posizione registrata. Puoi disattivare ciascuna delle due fonti con il filtro Fonte.

Quando quell'area raggiunge la Baviera, Trova sentieri propone di scaricare i sentieri ufficiali della Baviera. Solo se accetti, l'app chiede quel file all'ente cartografico bavarese (`geodaten.bayern.de`). È uguale per tutti: l'ente non riceve l'area, le tue tracce o la tua posizione registrata. La ricerca nei sentieri scaricati avviene sul telefono. L'app chiede un file più recente solo quando glielo dici, e puoi eliminare i sentieri in qualsiasi momento.

Con il routing online attivo, l'app companion invia a BRouter (`brouter.de`) i punti del percorso da calcolare. Possono includere la tua posizione attuale, per esempio quando un percorso parte da dove ti trovi. «Allinea ai sentieri» invia punti della registrazione scelta, circa uno ogni 200 metri, quando i dati di routing della sua zona non sono sul telefono. Il routing online è disattivato finché non lo attivi. Quando è disattivato, i percorsi vengono calcolati sul telefono.

Quando attivi la sovrapposizione Segnali nell’app companion, la mappa richiede a OpenSeaMap i riquadri dei segnali marittimi per l’area visualizzata. La sovrapposizione è disattivata finché non la attivi e smette di richiedere riquadri quando la disattivi. Quando scegli la mappa Open Waters: Seamap, stile, riquadri, caratteri e simboli vengono richiesti a Open Waters e VersaTiles per l’area visualizzata. Nessuno dei servizi riceve le tue tracce o la posizione registrata.

Quando attivi Radar pioggia, Fulmini, Manto nevoso o Punti di calore sulla mappa dell'app companion, l'app richiede immagini radar a NOAA/NWS (Stati Uniti) o a EUMETNET OPERA (Europa, fornite da EUMETSAT), immagini dei fulmini a EUMETSAT oppure immagini della neve o dei punti di calore a NASA GIBS. Queste richieste includono l'area di mappa visualizzata, o per il radar europeo le parti dell'immagine che la coprono, e l'ora dell'immagine o il giorno UTC; per la neve anche i giorni precedenti. L'app chiede inoltre a ogni servizio l'ora della sua ultima immagine, senza una posizione sulla mappa. Il radar pioggia non invia richieste finché la mappa non mostra né gli Stati Uniti né l'Europa, e Fulmini nessuna finché non mostra né l'Europa né l'Africa. Le richieste terminano quando disattivi la sovrapposizione, nascondi la mappa, passi alla vista 3D oppure esci dall'app. Nessuno dei servizi riceve le tue tracce o la tua posizione registrata. Le sovrapposizioni non sono offerte come download offline, ma le immagini viste di recente possono restare nella cache della mappa.

Come per le normali richieste internet, i fornitori possono ricevere anche metadati standard come indirizzo IP, ora della richiesta, user agent e informazioni di connessione simili.

Quando richiedi il meteo nell'app companion, vengono inviate a Open-Meteo la coordinata scelta per la previsione e, se disponibile, la quota del percorso. Puoi scegliere un punto GPX, un luogo sulla mappa o nella ricerca, oppure la posizione attuale del telefono. Quest'ultima usa una sola posizione recente dopo il permesso in primo piano; non attiva il tracciamento in background né la registrazione. Il meteo viene richiesto solo quando scegli di caricarlo, selezionarlo o aggiornarlo. L'acquisizione della posizione si interrompe quando lasci la pagina meteo o l'app passa in background. Per mostrare il meteo sulla mappa viene inviata una griglia di massimo 256 coordinate intorno all'attività pianificata o al centro della mappa quando lo attivi, quando apri, modifichi, chiudi o nascondi un'attività mentre è attivo, oppure quando lo aggiorni. Le previsioni sono conservate in modo limitato nello spazio privato dell'app per l'uso offline.

Con la ricerca online di luoghi e indirizzi attiva, le ricerche di luoghi usano Photon, comprese quelle che partono da sole quando fai una pausa dopo aver digitato almeno tre caratteri. Gli indirizzi postali francesi sono cercati prima con IGN Géoplateforme (Base Adresse Nationale), con Photon come alternativa. Photon riceve il testo digitato o inviato e le coordinate del centro mappa per orientare i risultati; IGN riceve indirizzo e codice postale digitati o inviati. Con la ricerca online attiva, l'app companion invia anche una volta a Photon il punto della previsione, arrotondato a circa 100 m, per dare un nome alla località o zona mostrata accanto alle coordinate; il nome viene salvato con la previsione sul telefono. Disattivando la ricerca online si cercano solo i file POI scaricati. Testi e indirizzi sono esclusi dai registri diagnostici di ricerca di GlanceMap.

La vista sperimentale 3D del terreno rappresenta sul dispositivo i dati altimetrici locali, le tracce visibili e l'ultima posizione. Le mappe offline sono rappresentate localmente; scegliendo una mappa raster online, il fornitore riceve richieste di tessere per l'area visualizzata. Se l'altimetria online è attiva e mancano dati locali, le richieste di tessere del terreno vanno anche a Mapterhorn (`tiles.mapterhorn.com`). Tracce e posizione non vengono caricate su un servizio di rendering 3D.

La Libreria dell'app companion mostra una piccola anteprima di ogni mappa online per l'area visualizzata in quel momento dalla tua mappa, che può includere la tua posizione. Quando un'anteprima compare sullo schermo e non è ancora salvata sul dispositivo, l'app richiede quell'area al fornitore della mappa, anche se non la selezioni mai. Se una mappa regionale non copre l'area, l'anteprima mostra il centro della propria copertura. Le anteprime sono conservate in una cache limitata sul dispositivo.

Fornitori usati dalla configurazione attuale dell'app:

- `photon.komoot.io` (ricerca online di luoghi)
- `refuges.info`
- `overpass-api.de`
- `tile.openstreetmap.org`
- `a.tile.opentopomap.org`, `tiles.openfreemap.org` (anche la sovrapposizione Nomi), `a.tile-cyclosm.openstreetmap.fr`, `server.arcgisonline.com` (Esri), `sgx.geodatenzentrum.de` (TopPlusOpen) (mappe online mondiali)
- `tile.tracestrack.com`, `api.maptiler.com` (mappe online, solo nelle versioni configurate per usarle)
- `data.geopf.fr` (mappe IGN della Francia e sovrapposizione Parchi e riserve in Francia, ricerca di indirizzi postali francesi)
- `wmts.geo.admin.ch`, `wms.geo.admin.ch` (mappe swisstopo, sovrapposizioni Parchi e riserve e Zone di quiete in Svizzera)
- `www.lfu.bayern.de` (sovrapposizione facoltativa Parchi e riserve in Baviera)
- `kart.miljodirektoratet.no` (sovrapposizione facoltativa Parchi e riserve in Norvegia)
- `services3.arcgis.com` (sovrapposizione facoltativa Zone di quiete in Tirolo; vengono chieste tutte le zone del Tirolo in una volta, non l'area visualizzata)
- `mapsneu.wien.gv.at` (Austria), `ags.cuzk.gov.cz` (Cechia), `wmtsod1.bayernwolke.de` (Baviera), `geomap.reteunitaria.piemonte.it` (Piemonte), `geoservices.buergernetz.bz.it` (Alto Adige), `cache.kartverket.no` (Norvegia), `www.ign.es` (Spagna), `geoserveis.icgc.cat` (Catalogna), `cyberjapandata.gsi.go.jp` (Giappone), `maps.six.nsw.gov.au` (Nuovo Galles del Sud), `basemap.nationalmap.gov` (Stati Uniti) (mappe online nazionali e regionali)
- `tile.waymarkedtrails.org`, `hiking.waymarkedtrails.org` (sovrapposizioni dei percorsi, Trova sentieri)
- `api3.geo.admin.ch` (Trova sentieri in Svizzera e Liechtenstein)
- `geodaten.bayern.de` (download facoltativo dei sentieri della Baviera)
- `tiles.opensnowmap.org` (sovrapposizione facoltativa delle piste da sci)
- `gps.tile.openstreetmap.org` (sovrapposizione facoltativa delle tracce GPS)
- `tiles.mapterhorn.com` (ombreggiatura e altimetria online, download dell'altimetria)
- `tiles.openseamap.org` (sovrapposizione facoltativa dei segnali marittimi)
- `tiles.openwaters.io`, `tiles.versatiles.org` (mappa Open Waters: Seamap)
- `opengeo.ncep.noaa.gov` (radar pioggia facoltativo, Stati Uniti)
- `s3.r1.cloud.eumetsat.int` (radar pioggia facoltativo, Europa)
- `view.eumetsat.int` (fulmini facoltativi, Europa e Africa)
- `gibs.earthdata.nasa.gov` (manto nevoso e punti di calore facoltativi)
- `brouter.de` (file per il calcolo dei percorsi, routing online facoltativo)
- `download.mapsforge.org`
- `arkluz.com`
- `api.open-meteo.com` (quando richiedi il meteo)

I siti esterni per scaricare mappe o GPX aperti dall'app companion seguono le proprie informative sulla privacy.

### 2. Tracciamento live opzionale tramite Arkluz

Avviando Tracciamento live dall'app companion vengono inviati ad Arkluz posizione GPS, data e ora, precisione, quota e velocità opzionali, batteria, nome gruppo, password e nome partecipante, email opzionali di notifica e allarme e impostazioni allarmi assenza di movimento.

Se aggiungi un percorso GPX o un commento, vengono caricati su Arkluz per il gruppo. Se la rete non consegna i dati, l'app può accodare temporaneamente punti GPS locali e riprovare più tardi. Si prevede che Arkluz elimini automaticamente tracce e posizioni live dopo 7 giorni.

### 3. Trasferimento file telefono/orologio

I file scelti vengono trasferiti tra telefono e orologio tramite i canali Google Wear OS e, in alcuni casi, tramite HTTP locale su Wi-Fi protetto da token nella tua rete locale.

Non gestiamo un servizio cloud dedicato a questi trasferimenti.

### 4. Esportazione diagnostica avviata dall'utente

Se esporti o invii la diagnostica via email, i contenuti scelti vengono allegati a una bozza o condivisi con l'app selezionata. Il tuo provider email o altra destinazione gestisce l'invio secondo le proprie politiche.

### 5. Servizi Firebase opzionali, se configurati in una versione di rilascio

Il codice GlanceMap contiene una possibile integrazione futura opzionale con Firebase Analytics e Firebase Crashlytics.

Nella configurazione attuale esaminata, Firebase non è attivo e GlanceMap non invia a Firebase analisi o rapporti sugli arresti.

Se Firebase viene attivato in futuro, Google o Firebase possono trattare eventi di analisi, diagnostica arresti, metadati di dispositivo/app e dati prestazioni secondo termini e pratiche privacy di Google. Prima del rilascio andrebbero rivisti il modulo Sicurezza dei dati Google Play e questa informativa.

## Condivisione

Possiamo condividere dati solo quando necessario per le funzioni che scegli di usare:

- Con i componenti di comunicazione Wear OS / Google Play services per collegare telefono e orologio e trasferire dati.
- Con i fornitori esterni che usi direttamente per scaricare mappe, POI, percorsi o terreno, e con Open-Meteo quando richiedi il meteo.
- Con Arkluz quando usi Tracciamento live opzionale.
- Con l'app email o condivisione scelta e il relativo fornitore quando invii manualmente diagnostica o file esportati.
- Con Firebase o Google solo se Firebase è attivo nella versione che installi.

Non vendiamo i tuoi dati personali.

## Archiviazione, conservazione ed eliminazione

- Mappe importate, file GPX, database POI, pacchetti percorsi, impostazioni e dati simili restano in genere sui tuoi dispositivi finché li elimini, cancelli i dati dell'app o la disinstalli.
- Le cache temporanee possono essere rimosse automaticamente o con le funzioni di pulizia integrate.
- Le previsioni meteo, compresi la coordinata scelta, la quota opzionale del percorso, i valori previsti e l'ora di recupero, sono conservate nello spazio privato dell'app companion per restare disponibili offline. L'app mantiene una cronologia limitata (fino a 12 previsioni per zona del percorso e 96 in totale), sostituisce automaticamente le più vecchie e la rimuove quando cancelli i dati dell'app companion o la disinstalli.
- Cronologia trasferimenti, ultimi parametri download/importazione e stato dell'aiuto possono restare locali finché cancellati, sovrascritti o rimossi con i dati dell'app.
- Impostazioni gruppo, password, email, bozze commenti, riferimento GPX e posizioni in attesa del Tracciamento live possono restare locali finché cancellati, sovrascritti, inviati, rimossi dal logout, dalla pulizia o con i dati dell'app.
- File locali di arresti e diagnostica possono restare sul dispositivo finché sovrascritti, cancellati o finché l'app viene disinstallata.
- I file diagnostici preparati per email possono restare nella cache finché puliti dall'app, dal sistema o da te.
- GlanceMap non richiede un account, quindi non esiste un profilo cloud associato da eliminare.

## Sicurezza

- L'app conserva i dati principalmente in aree private e usa `FileProvider` di Android per la condivisione controllata dei file quando necessario.
- Le richieste ai fornitori esterni nella configurazione attuale usano generalmente HTTPS.
- Le richieste Tracciamento live ad Arkluz usano HTTPS nella configurazione di rilascio.
- Il trasferimento Wi-Fi locale telefono/orologio usa attualmente HTTP locale protetto da token nella tua rete e non va considerato archiviazione internet cifrata end-to-end.
- Nessun metodo di archiviazione o invio è perfettamente sicuro; servizi e app di terzi scelti hanno proprie pratiche di sicurezza.

## Le tue scelte

Puoi:

- Concedere o negare permessi come posizione, notifiche e accesso Bluetooth.
- Decidere quali file importare, generare, trasferire o esportare.
- Decidere se creare o unirti a un gruppo Tracciamento live, avviarlo/fermarlo, aggiungere GPX/commenti o configurare email di notifica e allarme.
- Decidere se avviare l'acquisizione diagnostica o inviarla via email.
- Gestire o eliminare file locali, cache e dati dell'app dall'app o dalle impostazioni Android.
- Disinstallare l'app per rimuovere i dati locali dal dispositivo, secondo il normale comportamento Android e tenendo conto dei file esportati altrove.

## Minori

GlanceMap non è progettato come app per bambini.

## Modifiche a questa informativa

Possiamo aggiornare questa informativa quando l'app cambia. Aggiorneremo la data «Ultimo aggiornamento» per modifiche sostanziali.

## Contatti

Domande o richieste sulla privacy possono essere inviate a:

`Glancemap@protonmail.com`
