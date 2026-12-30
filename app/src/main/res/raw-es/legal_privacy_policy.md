# Política de privacidad de GlanceMap

Última actualización: 2026-12-25

Esta política se aplica a GlanceMap, incluida la app Wear OS del reloj y su app complementaria Android, distribuidas con el nombre GlanceMap y el paquete `com.glancemap.glancemapwearos`.

Contacto de privacidad: `Glancemap@protonmail.com`

## Resumen

GlanceMap está diseñado para funcionar principalmente en tus propios dispositivos. La mayor parte de la navegación, el dibujo de mapas, el almacenamiento, los ajustes y las transferencias entre teléfono y reloj se realizan localmente en ambos dispositivos.

No exigimos crear una cuenta para usar la app. No vendemos tus datos personales. No usamos tu ubicación ni tus archivos con fines publicitarios.

## Datos a los que accedemos y motivos

### 1. Datos de ubicación en el reloj y la app del teléfono

- Ubicación precisa o aproximada, si das permiso.
- Se usa para navegación en directo, centrado del mapa, guiado de rutas, hora estimada de llegada, brújula y ubicación, y funciones GPS relacionadas en primer plano.
- Si eliges Seguimiento en directo en la app del teléfono, la ubicación del teléfono se envía a Arkluz para publicar tu recorrido en el grupo configurado. Si activas «Iniciar con REC», empieza con cada grabación que inicies en el teléfono y se detiene cuando esa grabación termina.
- Las grabaciones, el guiado de rutas y las sesiones de Seguimiento en directo que inicies pueden seguir usando la ubicación con la pantalla apagada o la app no visible. Durante ese tiempo funciona un servicio en primer plano con una notificación, y el uso de la ubicación para la sesión termina cuando la finalizas.
- La app del teléfono también puede pedir la ubicación en segundo plano (`ACCESS_BACKGROUND_LOCATION`, que Android muestra como «Permitir todo el tiempo»). Solo la pide al iniciar Seguimiento en directo, para que tu posición compartida se siga actualizando aunque la app esté cerrada o no se esté usando. Este permiso es opcional: puedes rechazarlo e iniciar igualmente Seguimiento en directo, y puedes revocarlo en cualquier momento en los ajustes de Android. La app del reloj no lo solicita.

### 2. Archivos y contenido del usuario

- Archivos que decides importar, abrir, generar, guardar, transferir o exportar, incluidos `.gpx`, `.map`, `.poi`, `.rd5` y archivos de diagnóstico.
- Se usan para mostrar mapas, rutas, POI y datos de rutas, transferir entre teléfono y reloj y exportar diagnósticos opcionales.
- Estos archivos pueden contener información personal o sensible según su contenido.

### Compartir actividades con Health Connect

Si lo permites en Health Connect y decides enviar una actividad grabada, la app del teléfono escribe en Health Connect, en tu teléfono, estos datos de esa actividad cuando la grabación los contiene: título, tipo de actividad, tiempo y pausas, ruta GPS con altitud, distancia, desnivel positivo, calorías activas y totales, frecuencia cardíaca, velocidad, cadencia y potencia. Puedes permitir solo algunos. GlanceMap envía una actividad cuando tú lo pides o, si activas el envío automático en sus ajustes, cada grabación nueva en cuanto se guarda en el teléfono. No lee datos de Health Connect. Otras apps solo pueden leer lo escrito si lo permites en Health Connect; se aplican sus propias políticas de privacidad. Puedes cambiar el acceso o eliminar estos datos en Health Connect.

### 3. Información de dispositivo, app y conexión

- Versión de app, modelo de dispositivo, versión Android/Wear OS, estado de notificaciones y permisos de ubicación, Bluetooth y notificaciones; estado de Bluetooth, Wi-Fi y red; relojes cercanos, estado de transferencias, identificadores de relojes seleccionados y metadatos locales como nombres y tamaños de archivos.
- Se usa para vinculación, transferencias, compatibilidad, notificaciones, depuración y rendimiento.

### 4. Diagnóstico e información de cierres inesperados

- La app puede guardar notas de cierres inesperados y registros de diagnóstico localmente en el dispositivo.
- Si exportas diagnósticos manualmente, el informe puede incluir detalles de app y dispositivo, líneas de registro, trazas de errores, transferencias, fechas y horas, nombres de archivos seleccionados y, si la captura está activada, telemetría de ubicación o GNSS.
- La captura de diagnóstico opcional de la app del teléfono también registra resultados generales e indicadores de funciones de la importación GPX, Plan de viaje, el tiempo y Reloj en directo. Esas entradas excluyen deliberadamente el texto GPX, los títulos e identificadores de rutas, las coordenadas, las notas de viaje, las fechas y horas previstas, los valores de la previsión y los valores en directo de distancia, ritmo, altitud y hora estimada de llegada.
- Los diagnósticos sirven para resolver problemas y solo salen del dispositivo cuando decides expresamente enviarlos o exportarlos.

### 5. Ajustes y preferencias locales

- Preferencias como unidades, intervalo GPS, opciones del mapa, últimos parámetros de importación o descarga, historial de transferencias y temas elegidos.
- Ajustes de Seguimiento en directo como nombre de grupo, contraseñas de participante y espectador, nombre de participante, correos opcionales para notificaciones y alertas, intervalo de alerta por inactividad, comentarios en borrador y referencia GPX seleccionada.
- Se usan para recordar tu configuración y facilitar usos posteriores.

## Cuándo salen datos de tu dispositivo

Los datos pueden salir de tu dispositivo en estas situaciones:

### 1. Descargas solicitadas por el usuario a proveedores externos

Al solicitar POI, rutas, altitud, vistas previas de mapas o datos similares en línea, la app envía al proveedor elegido lo necesario para atender la solicitud: por ejemplo, el área geográfica seleccionada (cuadro delimitador), nombres de teselas de rutas, coordenadas de teselas del mapa o archivos solicitados.

Cuando muestras un mapa en línea en la app del teléfono, o comparas dos, la app solicita al proveedor de ese mapa las imágenes de la zona visible. Esa zona puede incluir tu propia ubicación. Las capas Rutas de senderismo, Rutas de invierno, Pistas de esquí, Trazas GPS, Parques y reservas, Zonas de tranquilidad y Nombres funcionan igual, también sobre un mapa sin conexión. Parques y reservas y Zonas de tranquilidad solo consultan los servicios de los países visibles en el mapa. Las capas están desactivadas hasta que las activas y dejan de solicitar imágenes cuando las desactivas. Estos proveedores no reciben tus tracks ni tu ubicación grabada.

Cuando abres Buscar senderos en la app del teléfono, esta pide a Waymarked Trails los senderos de la zona que muestra el mapa, y de nuevo cuando mueves el mapa a otra zona. Después pide los detalles de senderos de la lista y del sendero que abras. Waymarked Trails no recibe tus tracks ni tu ubicación grabada. Cuando esa zona alcanza Suiza o Liechtenstein, Buscar senderos también pide al geoportal federal suizo (`api3.geo.admin.ch`) las rutas de SchweizMobil de la zona y las altitudes a lo largo de esas rutas. Tampoco recibe tus tracks ni tu ubicación grabada. Puedes desactivar cualquiera de las dos fuentes con el filtro Fuente.

Cuando esa zona alcanza Baviera, Buscar senderos ofrece descargar los senderos oficiales de Baviera. Solo si aceptas, la app pide ese archivo al servicio cartográfico bávaro (`geodaten.bayern.de`). Es igual para todo el mundo: el servicio no recibe la zona, tus tracks ni tu ubicación grabada. La búsqueda en los senderos descargados se hace en el teléfono. La app solo pide un archivo más reciente cuando se lo indicas, y puedes borrar los senderos en cualquier momento.

Con el enrutamiento en línea activado, la app del teléfono envía a BRouter (`brouter.de`) los puntos de la ruta que debe calcular. Pueden incluir tu ubicación actual, por ejemplo cuando una ruta empieza donde estás. «Ajustar a senderos» envía puntos de la grabación elegida, más o menos uno cada 200 metros, cuando los datos de enrutamiento de su zona no están en el teléfono. El enrutamiento en línea está desactivado hasta que lo activas. Cuando está desactivado, las rutas se calculan en el teléfono.

Cuando activas la capa Balizas en la aplicación complementaria, el mapa solicita a OpenSeaMap las teselas de balizas marítimas de la zona visible. La capa está desactivada hasta que la activas y deja de solicitar teselas cuando la desactivas. Cuando eliges el mapa Open Waters: Seamap, su estilo, teselas, fuentes y símbolos se solicitan a Open Waters y VersaTiles para la zona visible. Ninguno de los servicios recibe tus tracks ni tu ubicación grabada.

Cuando activas Radar de lluvia, Rayos, Manto de nieve o Focos de calor en el mapa de la aplicación complementaria, la aplicación solicita imágenes de radar a NOAA/NWS (Estados Unidos) o a EUMETNET OPERA (Europa, ofrecidas por EUMETSAT), imágenes de rayos a EUMETSAT o imágenes de nieve o de focos de calor a NASA GIBS. Estas solicitudes incluyen la zona del mapa que se ve, o en el radar europeo las partes de la imagen que la cubren, y la hora de la imagen o el día UTC; para la nieve, también los días anteriores. La aplicación también pregunta a cada servicio la hora de su última imagen, sin posición en el mapa. El radar de lluvia no envía solicitudes mientras el mapa no muestre ni EE. UU. ni Europa, y Rayos ninguna mientras no muestre ni Europa ni África. Las solicitudes terminan cuando desactivas la capa, ocultas el mapa, cambias a la vista 3D o sales de la aplicación. Ninguno de los servicios recibe tus tracks ni tu ubicación grabada. Estas capas no se ofrecen como descarga sin conexión, pero las imágenes vistas hace poco pueden quedar en la caché del mapa.

Como en las solicitudes normales de internet, los proveedores también pueden recibir metadatos como tu dirección IP, hora de solicitud, agente de usuario u otros datos de conexión.

Al solicitar el tiempo en la app del teléfono, se envían a Open-Meteo la coordenada elegida para la previsión y, si procede, la elevación de la ruta. Puedes elegir un punto GPX, un lugar del mapa o de la búsqueda, o la ubicación actual del teléfono. Esta última usa una única ubicación reciente tras conceder permiso en primer plano; no activa el seguimiento en segundo plano ni la grabación. El tiempo solo se solicita cuando decides cargarlo, seleccionarlo o actualizarlo. La obtención de la ubicación se detiene al salir de la página del tiempo o al pasar la app a segundo plano. Para mostrar el tiempo en el mapa se envía una cuadrícula de hasta 256 coordenadas alrededor de tu actividad planificada o del centro del mapa cuando lo activas, cuando abres, cambias, cierras u ocultas una actividad mientras está activo, o cuando lo actualizas. Las previsiones se guardan de forma limitada en el almacenamiento privado de la app para su uso sin conexión.

Con la búsqueda de lugares y direcciones en línea activada, las búsquedas de lugares se envían a Photon, incluidas las que se inician solas cuando haces una pausa al escribir al menos tres caracteres. Las direcciones postales francesas se consultan primero en IGN Géoplateforme (Base Adresse Nationale), con Photon como alternativa. Photon recibe el texto escrito o enviado y las coordenadas del centro del mapa para orientar los resultados; IGN recibe la dirección y el código postal escritos o enviados. Con la búsqueda en línea activada, la app del teléfono también envía una vez a Photon el punto de la previsión, redondeado a unos 100 m, para nombrar la localidad o zona que se muestra junto a las coordenadas; el nombre se guarda con la previsión en el teléfono. Al desactivar la búsqueda en línea solo se consultan archivos POI descargados. Los textos y direcciones se excluyen de los registros de diagnóstico de búsqueda de GlanceMap.

La vista experimental del terreno en 3D representa en el dispositivo los datos de elevación locales, las rutas visibles y la última ubicación. Los mapas sin conexión se representan localmente; al elegir un mapa ráster en línea, el proveedor recibe solicitudes de teselas de la zona visualizada. Si la elevación en línea está activada y faltan datos locales, también se solicitan teselas a Mapterhorn (`tiles.mapterhorn.com`). Las rutas y la ubicación no se envían a un servicio de renderizado 3D.

La Biblioteca de la app del teléfono muestra una pequeña vista previa de cada mapa en línea con la zona que muestra tu mapa en ese momento, que puede incluir tu propia ubicación. Cuando una vista previa aparece en pantalla y aún no está guardada en el dispositivo, la app solicita esa zona al proveedor del mapa, aunque nunca lo selecciones. Si un mapa regional no cubre la zona, la vista previa muestra el centro de su propia cobertura. Las vistas previas se guardan en una caché limitada en el dispositivo.

Proveedores usados por la configuración actual de la app:

- `photon.komoot.io` (búsqueda de lugares en línea)
- `refuges.info`
- `overpass-api.de`
- `tile.openstreetmap.org`
- `a.tile.opentopomap.org`, `tiles.openfreemap.org` (también la capa Nombres), `a.tile-cyclosm.openstreetmap.fr`, `server.arcgisonline.com` (Esri), `sgx.geodatenzentrum.de` (TopPlusOpen) (mapas en línea mundiales)
- `tile.tracestrack.com`, `api.maptiler.com` (mapas en línea, solo en versiones configuradas para ellos)
- `data.geopf.fr` (mapas IGN de Francia y la capa Parques y reservas en Francia, búsqueda de direcciones postales francesas)
- `wmts.geo.admin.ch`, `wms.geo.admin.ch` (mapas de swisstopo, capas Parques y reservas y Zonas de tranquilidad en Suiza)
- `www.lfu.bayern.de` (capa opcional Parques y reservas en Baviera)
- `kart.miljodirektoratet.no` (capa opcional Parques y reservas en Noruega)
- `services3.arcgis.com` (capa opcional Zonas de tranquilidad en el Tirol; se le piden todas las zonas del Tirol de una vez, no la zona visible)
- `mapsneu.wien.gv.at` (Austria), `ags.cuzk.gov.cz` (Chequia), `wmtsod1.bayernwolke.de` (Baviera), `geomap.reteunitaria.piemonte.it` (Piamonte), `geoservices.buergernetz.bz.it` (Tirol del Sur), `cache.kartverket.no` (Noruega), `www.ign.es` (España), `geoserveis.icgc.cat` (Cataluña), `cyberjapandata.gsi.go.jp` (Japón), `maps.six.nsw.gov.au` (Nueva Gales del Sur), `basemap.nationalmap.gov` (Estados Unidos) (mapas en línea nacionales y regionales)
- `tile.waymarkedtrails.org`, `hiking.waymarkedtrails.org` (capas de rutas, Buscar senderos)
- `api3.geo.admin.ch` (Buscar senderos en Suiza y Liechtenstein)
- `geodaten.bayern.de` (descarga opcional de los senderos de Baviera)
- `tiles.opensnowmap.org` (capa opcional de pistas de esquí)
- `gps.tile.openstreetmap.org` (capa opcional de trazas GPS)
- `tiles.mapterhorn.com` (sombreado y elevación en línea, descargas de elevación)
- `tiles.openseamap.org` (capa opcional de balizas marítimas)
- `tiles.openwaters.io`, `tiles.versatiles.org` (mapa Open Waters: Seamap)
- `opengeo.ncep.noaa.gov` (radar de lluvia opcional, Estados Unidos)
- `s3.r1.cloud.eumetsat.int` (radar de lluvia opcional, Europa)
- `view.eumetsat.int` (rayos opcionales, Europa y África)
- `gibs.earthdata.nasa.gov` (manto de nieve y focos de calor opcionales)
- `brouter.de` (archivos de rutas, enrutamiento en línea opcional)
- `download.mapsforge.org`
- `arkluz.com`
- `api.open-meteo.com` (al solicitar el tiempo)

Los sitios externos de descarga de mapas o GPX abiertos desde la app del teléfono se rigen por sus propias políticas de privacidad.

### 2. Seguimiento en directo opcional mediante Arkluz

Al iniciar Seguimiento en directo desde la app del teléfono, se envían a Arkluz posición GPS, fecha y hora, precisión, altitud y velocidad opcionales, batería, nombre del grupo, contraseña y nombre del participante, correos opcionales de notificación y alerta, y ajustes de alertas por inactividad.

Si añades una ruta GPX o un comentario, también se suben a Arkluz para el grupo. Si falla la red, la app puede guardar puntos GPS en cola localmente y reintentar más tarde. Se espera que Arkluz elimine automáticamente recorridos y posiciones en directo después de 7 días.

### 3. Transferencia de archivos entre teléfono y reloj

Los archivos elegidos se transfieren entre teléfono y reloj por los canales de comunicación Google Wear OS y, en algunos casos, por HTTP local sobre Wi-Fi protegido con un token en tu red local.

No operamos un servicio en la nube dedicado a estas transferencias.

### 4. Exportación de diagnósticos iniciada por el usuario

Si exportas o envías diagnósticos por correo, el contenido seleccionado se adjunta a un borrador o se comparte con la app elegida. Tu proveedor de correo u otro destino gestiona ese envío bajo sus propias políticas.

### 5. Servicios Firebase opcionales, si se configuran en una versión de distribución

El código de GlanceMap contiene una vía de integración futura opcional para Firebase Analytics y Firebase Crashlytics.

En la configuración actual revisada, Firebase no está activado y GlanceMap no le envía análisis ni informes de cierres inesperados.

Si se activa Firebase en una versión futura, Google o Firebase pueden tratar eventos de análisis, diagnósticos de cierres, metadatos y datos de rendimiento según sus condiciones y prácticas de privacidad. Antes de publicar, deberán revisarse de nuevo esta política y el formulario de seguridad de datos de Google Play.

## Comunicación de datos

Solo podemos compartir datos cuando sea necesario para las funciones que eliges usar:

- Con componentes de comunicación Wear OS y Google Play services que conectan el teléfono y el reloj y transfieren datos.
- Con los proveedores externos que usas directamente para descargar mapas, POI, rutas o relieve, y con Open-Meteo cuando solicitas el tiempo.
- Con Arkluz al usar Seguimiento en directo opcional.
- Con tu app elegida de correo o compartir y su proveedor cuando envías manualmente diagnósticos o archivos exportados.
- Con Firebase o Google solo si Firebase está activado en la versión instalada.

No vendemos tus datos personales.

## Almacenamiento, conservación y eliminación

- Los mapas importados, GPX, bases POI, paquetes de rutas, ajustes y datos similares se guardan normalmente en tus dispositivos hasta que los borras, vacías los datos de la app o la desinstalas.
- Las cachés temporales pueden borrarse automáticamente o con las funciones de limpieza.
- Las previsiones del tiempo, incluidas la coordenada elegida, la elevación opcional de la ruta, los valores previstos y la hora de obtención, se guardan en el almacenamiento privado de la app del teléfono para que sigan disponibles sin conexión. La app conserva un historial limitado (hasta 12 previsiones por zona de ruta y 96 en total), sustituye automáticamente las más antiguas y lo elimina cuando borras los datos de la app del teléfono o la desinstalas.
- El historial de transferencias, los últimos parámetros de descarga o importación y el estado de ayuda pueden permanecer localmente hasta borrarse, sobrescribirse o eliminarse con los datos de la app.
- Los ajustes de grupo, contraseñas, correos, borradores, referencia GPX y posiciones pendientes de Seguimiento en directo pueden permanecer localmente hasta borrarse, sobrescribirse, enviarse, cerrar sesión, realizar una limpieza o borrar los datos de la app.
- Los archivos locales de cierres y diagnóstico pueden permanecer en el dispositivo hasta sobrescribirse, borrarse o desinstalar la app.
- Los diagnósticos preparados para correo pueden permanecer en la caché hasta que los borre la app, el sistema o tú.
- GlanceMap no exige una cuenta, por lo que no existe un perfil en la nube asociado que debas borrar.

## Seguridad

- La app guarda principalmente los datos en su almacenamiento privado y utiliza `FileProvider` de Android para compartir archivos de forma controlada cuando es necesario.
- Las solicitudes a proveedores externos en la configuración actual usan normalmente HTTPS.
- Las solicitudes de Seguimiento en directo a Arkluz usan HTTPS en la configuración de distribución.
- La transferencia Wi-Fi local del teléfono al reloj usa actualmente HTTP local protegido con un token en tu red; no debe considerarse almacenamiento de internet cifrado de extremo a extremo.
- Ningún almacenamiento o envío es perfectamente seguro; los servicios y apps de terceros que eliges tienen sus propias prácticas de seguridad.

## Tus opciones

Puedes:

- Conceder o denegar permisos de ubicación, notificaciones o Bluetooth.
- Decidir qué archivos importar, generar, transferir o exportar.
- Decidir si crear o unirte a un grupo de Seguimiento en directo, iniciarlo o detenerlo, añadir GPX y comentarios o configurar correos de notificación y alerta.
- Decidir si iniciar la captura de diagnóstico o enviarlo por correo.
- Gestionar o borrar archivos locales, cachés y datos de la app desde la app o los ajustes Android.
- Desinstalar la app para borrar sus datos locales del dispositivo, sujeto al comportamiento normal de Android y a los archivos exportados a otros destinos.

## Menores

GlanceMap no está diseñado como app infantil.

## Cambios en esta política

Podemos actualizar esta política al cambiar la app. Modificaremos la fecha «Última actualización» cuando haya cambios importantes.

## Contacto

Puedes enviar preguntas o solicitudes de privacidad a:

`Glancemap@protonmail.com`
