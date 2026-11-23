# Lector de novelas para Android

Aplicación personal para organizar novelas chinas, traducirlas al inglés y leer capítulos guardados sin conexión.

## Funciones

- Menú lateral oculto con Inicio, Libros, Descargas, Historial, Explorar y Traducción.
- Dashboard con última lectura, avance y estado de las descargas.
- Biblioteca con grupos; cada libro puede pertenecer a varios.
- Títulos en inglés con el título chino original como subtítulo.
- Historial por capítulo con posición, porcentaje y fecha.
- Cola para descargar y traducir una cantidad elegida de capítulos, con capítulo inicial, pausa y reanudación.
- Traducción de capítulos con Gemini, contexto y glosario por libro; Google ML Kit como respaldo local.
- Traducción automática de capítulos con **Samsung local** en dispositivos y paquetes de idioma compatibles, seleccionable para lectura y lotes offline.
- Traducción manual de capítulos con el traductor de Samsung en dispositivos compatibles: requiere confirmar cada parte y revisar antes de guardar. La integración automática del servicio del sistema sigue siendo experimental.
- Mejora de un tramo elegido de capítulos conservando el chino, el progreso y las versiones anteriores.
- Búsqueda en inglés o chino mediante el navegador integrado de la fuente; los resultados se presentan con títulos traducidos al inglés y el original en chino.
- Al tocar un resultado de xszj.org, una ficha muestra autor, descripción, estado, fecha de actualización, último capítulo y cantidad de capítulos disponibles. El libro se añade a la biblioteca solo al pulsar el botón correspondiente.
- Sugerencias por temas detectados en los títulos de la biblioteca.

## Instalar

La última versión publicada es [0.3.3](https://github.com/Nicox59/lector-novelas-android/releases/tag/v0.3.3). Los cambios 0.5.0 se compilan desde este repositorio; todavía no se han publicado como release.

El modelo de traducción necesita una descarga inicial por internet. Los capítulos y traducciones guardados quedan disponibles localmente. El sistema Android puede demorar los trabajos en segundo plano.

## Configurar la traducción

1. Abre el menú **Traducción** y guarda tu clave de Google AI Studio directamente en el dispositivo. La clave se cifra con Android Keystore, no se incluye en el APK ni en las copias de seguridad y no se muestra de nuevo en la interfaz.
2. Selecciona un modelo al que tu proyecto tenga acceso. El valor inicial es `gemini-3.5-flash-lite`; el modelo y su cuota dependen de tu cuenta de Google.
3. Usa **Probar Gemini con un fragmento** antes de traducir un lote.
4. En el catálogo del libro, configura **Glosario del libro**. Los títulos del catálogo y la búsqueda siguen utilizando traducción local para evitar solicitudes de nube en segundo plano.
5. En un capítulo, **Traducir de nuevo** conserva la versión anterior; puede consultarse y restaurarse desde **Versiones anteriores**. En Descargas, **Descargar más capítulos** comienza después del último capítulo con traducción guardada y permite elegir cuántos capítulos adicionales preparar. Si hay capítulos anteriores sin traducción, la aplicación lo indica y no los incluye automáticamente. **Mejorar traducciones** permite elegir el mismo tipo de tramo y procesa los que aún no tienen la traducción del proveedor y modelo elegidos; propone comenzar en el último capítulo leído. **Retomar** conserva el tramo seleccionado, su cantidad y el proveedor/modelo. Los lotes anteriores mantienen su tramo original hasta el capítulo 100 al actualizar.

Los títulos existentes se conservan al mejorar el cuerpo del capítulo. La traducción de títulos del catálogo usa ML Kit, sin solicitarlos a Gemini. Los títulos deben ocupar una sola línea y respetar un límite de longitud; la escritura rechaza una respuesta que parezca un capítulo y el lector vuelve al título chino si encuentra un encabezado inválido.

La actualización 0.4.2 repara títulos generados incorrectamente en versiones anteriores. Recupera un título válido del historial o usa el chino original, archiva el campo defectuoso en `invalid_translation_titles` y pausa los lotes Gemini afectados. Esta reparación no cambia los originales, los cuerpos traducidos ni el historial de lectura.

En modo automático, Gemini se usa con conexión validada y clave configurada. Sin conexión, se intenta la traducción del sistema y, si falla, ML Kit; este último necesita su modelo descargado previamente. Un fallo del sistema se recuerda durante 24 horas para evitar repetir la espera en cada capítulo; **Comprobar Galaxy AI** siempre permite una nueva prueba. Las traducciones locales quedan identificadas para poder mejorarlas después.

Si Gemini bloquea una respuesta o la entrega incompleta (por ejemplo, `PROHIBITED_CONTENT` o `RECITATION`), se intenta traducir el capítulo completo con Google ML Kit local. Si ya existe una traducción, se conserva; el motivo queda registrado para poder mejorarla después. Si falla también el respaldo, se conserva el contenido anterior y se indica el error. El lote termina como **Finalizado con pendientes** si quedan capítulos sin mejorar. Los problemas de conexión, HTTP 429 temporales y errores del servidor se reintentan con espera exponencial, hasta cuatro reintentos. Los errores de clave o cuota diaria confirmada detienen la cola. **Retomar** conserva el proveedor y modelo del lote; **Mejorar traducciones** usa los elegidos actualmente. Ambos evitan repetir los capítulos ya completados con ese proveedor y modelo.

Galaxy AI es experimental: en el Galaxy S24 FE probado, la API pública de Android devolvió cero capacidades y un error sin texto para solicitudes chino–inglés. La presencia de un paquete de idioma no garantiza acceso desde otras aplicaciones. El botón **Comprobar Galaxy AI** permite volver a probarlo tras actualizaciones del dispositivo.

## Compilar

Requisitos: JDK 17 o posterior compatible con Gradle, Android SDK Platform 35 y conexión para obtener las dependencias.

1. Clona el repositorio.
2. Crea `local.properties` indicando tu SDK: `sdk.dir=C:/ruta/al/Android/Sdk`.
3. Configura `JAVA_HOME` y ejecuta:

```powershell
.\gradlew.bat assembleDebug lintDebug
```

El APK se genera en `app/build/outputs/apk/debug/app-debug.apk`.

Para una instalación de prueba separada, que no requiere reemplazar la app instalada:

```powershell
.\gradlew.bat assemblePreview lintPreview
.\gradlew.bat -PtestBuildType=preview assemblePreviewAndroidTest
```

El APK queda en `app/build/outputs/apk/preview/app-preview.apk`, con paquete `cl.niar.lector.prueba` y nombre **Lector de novelas (prueba)**. No se distribuye la biblioteca del teléfono dentro del APK.

### Actualizar desde otro PC conservando los datos

La app instalada de prueba usa el paquete `cl.niar.lector.prueba`. Para actualizarla, compila **assemblePreview** y utiliza la misma clave de firma. El respaldo cifrado y autenticado está en `signing/reader.keystore.enc`; la contraseña de recuperación se entrega por separado y no está en GitHub. Los archivos `.sha256` contienen las huellas esperadas para verificar la restauración y el certificado.

1. Clona este repositorio privado en el otro PC con tu cuenta de GitHub.
2. Restaura la clave desde PowerShell. No requiere instalar módulos adicionales:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\Signing-Key.ps1 -Mode Restore
```

Introduce la contraseña del archivo de recuperación. La clave se escribe en `signing/reader.keystore`, que Git ignora. Una contraseña incorrecta o un respaldo alterado no escriben ninguna clave. Si ya existe otra clave en ese destino, el script se detiene sin reemplazarla.

3. Configura JDK 17 y Android SDK 35 como se indica arriba. Para futuras actualizaciones:

```powershell
git pull --ff-only
.\gradlew.bat assemblePreview lintPreview
adb install --no-streaming -r app/build/outputs/apk/preview/app-preview.apk
```

La compilación comprueba que el certificado sea el mismo que el de la app actual. Usa primero `signing/reader.keystore`; en el PC original también puede usar la clave Android existente si su certificado coincide. Una clave diferente detiene la compilación con instrucciones para restaurar la correcta, evitando generar por accidente una actualización incompatible.

`adb install -r` conserva la biblioteca y la configuración de la app existente. No desinstales la app para actualizarla. La biblioteca permanece en el teléfono; clonar GitHub no copia novelas ni claves de Gemini al otro PC. `git pull --ff-only` se detiene si hay divergencias o cambios locales que Git tendría que sobrescribir.

El respaldo usa AES-256-CBC y HMAC-SHA256 con claves separadas derivadas mediante PBKDF2-SHA256 (600 000 iteraciones), sal aleatoria y verificación antes de descifrar. Guarda la contraseña de recuperación fuera de GitHub. Las contraseñas internas y el alias del keystore son los estándares de la firma debug original; la protección del respaldo es la contraseña de recuperación independiente.

## Fuentes y límites actuales

En **Explorar**, el selector permite buscar en xszj.org o **Piaotia (piaotia.com)**. La fuente nueva tiene resultados nativos con título original/traducido, autor y descripción, ficha del libro y navegación entre páginas. 69shuba conserva la opción por enlace y el navegador de la fuente. No se integró WebNovel porque el acceso público no incluye todos sus capítulos.

Cada libro muestra su fuente. Las descargas, traducciones sin conexión y actualizaciones del catálogo usan la fuente de ese libro, independientemente del selector de búsqueda. Piaotia entrega su catálogo en una página. El texto se extrae entre los controles de inicio y final del capítulo, comprobando la identidad del libro; si faltan esos límites o se detecta una página adicional, se rechaza la descarga incompleta. La búsqueda usa la codificación GBK declarada por el sitio.

Desde la ficha de tu biblioteca o sus opciones, **Cambiar fuente…** permite pegar otra edición o buscarla en Piaotia. Antes de confirmar muestra las coincidencias del catálogo y permite indicar el capítulo para retomar. Solo se trasladan descargas, traducciones y lecturas con número y título original coincidentes; los datos restantes se conservan en un respaldo local. Los cambios se aplican en una transacción y detienen los lotes anteriores. **Respaldos de fuentes anteriores** permite recuperar una edición con su avance anterior y también respalda la edición que reemplaza. Eliminar definitivamente el libro elimina sus respaldos locales.

La integración de 69shuba devolvió HTTP 403 en el entorno probado. xszj.org se admite como fuente alternativa explícita; las ediciones y la numeración pueden diferir. Los capítulos paginados de esa fuente se reúnen antes de guardarse.

La búsqueda puede pedir CAPTCHA, que completa el usuario. No se ha verificado el recorrido completo de búsqueda después de esa verificación. Las recomendaciones son búsquedas por coincidencias temáticas en títulos, no un modelo personalizado.

La ficha usa la información publicada por xszj.org y cuenta los enlaces únicos del catálogo, hasta 50 páginas. Si no se puede consultar completo muestra un mínimo o indica que no está disponible. Se distingue el estado declarado por la fuente de un posible final indicado en el título del último capítulo. La descripción y el último título se traducen al inglés con ML Kit y puede consultarse la descripción original; una traducción automática puede contener errores.

La traducción es automática y su calidad varía, especialmente en nombres propios. La cola conserva cada capítulo terminado y puede retomarse tras un error. La consulta diaria actualiza el catálogo; no descarga automáticamente capítulos nuevos posteriores al lote solicitado ni envía avisos.

El proyecto y el APK no incluyen novelas ni la biblioteca del dispositivo. No se publican credenciales, rutas de SDK, bases de datos ni la clave de firma en claro. El repositorio privado conserva únicamente el respaldo cifrado de la firma y sus huellas; la contraseña de recuperación se mantiene fuera de GitHub.

## Verificación

Validación 0.5.0 en Samsung:

- Compilación de la app y del paquete de pruebas correctas; `lintPreview` sin errores.
- Veinte pruebas de análisis de fuentes, respaldo/cambio/restauración, migración desde esquema 10, eliminación de libros, ficha y rangos offline correctas.
- Prueba real de Piaotia correcta: búsqueda del título original, catálogo de 326 entradas, capítulos 11 y 316 completos y sincronización repetida sin duplicados, usando una biblioteca temporal.
- Prueba de interfaz correcta: Explorar, selector de fuente, resultados, ficha, importación a una biblioteca temporal y trabajos de descarga con las URLs de Piaotia.
- La reparación local solicitada conservó exactamente los originales, traducciones, motores y fechas de los diez primeros capítulos. El capítulo 11 correcto se descargó y se tradujo con Samsung local; el avance continuó en el capítulo 10 y quedó un respaldo restaurable de la edición anterior. Las filas de los demás libros se compararon con la copia previa y permanecieron iguales.
- No se descargó ni se revisó el texto de todos los capítulos de la fuente; se verificó su catálogo y las muestras indicadas. La disponibilidad depende del sitio.


Validación 0.4.4 en emulador Android:

- `assembleDebug`, `assemblePreview`, `assemblePreviewAndroidTest` y `lintPreview` correctos.
- Dieciocho pruebas instrumentadas correctas: incluyen una cola de 150 capítulos desde el 121, el libro completo de 387, límites inválidos, conservación del tramo al reanudar y migración desde esquema 8 sin perder los lotes existentes.
- La interfaz se probó con un libro de datos controlados: rechazó 999 capítulos desde el 121, aceptó 150 y mostró el tramo 121–270. Esta prueba reutiliza traducciones de prueba guardadas; no consume cuota de Gemini ni demuestra la descarga y traducción completa de un lote real.

Validación 0.4.2 en el teléfono:

- En 0.4.4, la ficha se probó en el teléfono con un resultado controlado y una novela real de xszj.org: navegación de ida y vuelta, descripción traducida, 387 capítulos, estado y fecha de la fuente; la biblioteca y el historial se compararon con una copia y no cambiaron. La búsqueda real tras completar CAPTCHA continúa pendiente de comprobación.

- En 0.4.3 se verificó la selección 34–100, el cómputo de 67 capítulos y la conservación de los títulos, originales y capítulos anteriores al tramo. La cola real pasó del 47 al 49 con Gemini; las 14 pruebas instrumentadas y `lintPreview` pasaron.

- `assemblePreview` y `lintPreview` correctos; persisten advertencias no bloqueantes.
- Trece pruebas instrumentadas: rechazo de respuestas truncadas/bloqueadas con su motivo, exclusión de texto de razonamiento, división sin pérdida de caracteres, migraciones desde esquemas 1, 4, 5 y 6, conservación de originales/progreso/versiones, pendientes por capítulo, límites temporales frente a cuota diaria, cifrado de la clave y recuperación de títulos que contenían capítulos inventados.
- La copia de una biblioteca real se migró de esquema 4 a 5 conservando sus 100 originales, 100 traducciones y todo el historial. Se verificó la integridad SQLite.
- Samsung se probó desde una app Android y mediante la API pública; no se obtuvo traducción utilizable. Esto no prueba que todas las funciones de Galaxy AI estén inaccesibles.
- La prueba real de Gemini confirmó ocho capítulos guardados y un rechazo `RECITATION` al traducir el capítulo 9. Las nueve pruebas de `TranslationFlowTest` no consumen cuota. El diagnóstico `TranslationLiveCheck` solo hace llamadas reales si se crea explícitamente el archivo `cache/allow-live-translation-check` en el dispositivo; lo consume antes de llamar y registra únicamente metadatos, sin credenciales ni texto de capítulos.
- La actualización 0.4.1 se instaló conservando la clave y se retomó el lote desde la interfaz: avanzó más allá del capítulo 9, guardó nuevas traducciones y registró los rechazos por capítulo sin interrumpir los siguientes. Se comprobaron por igualdad los originales, el historial, la posición de lectura y las ocho traducciones ya terminadas. El lote completo sigue sin verificarse.
- En la pantalla actualizada, Galaxy devolvió error de traducción del sistema (estado 1) y la prueba de Google local terminó correctamente. No se desconectó la red del teléfono para esta prueba.
- La recuperación se probó primero sobre una copia de la base afectada: corrigió los encabezados conservando exactamente los originales, cuerpos, versiones e historial de esa copia. La actualización instalada recuperó 39 títulos y los cotejó con el respaldo anterior al lote. La prueba opcional `TranslationTitleRecoveryTest.testIncidentFixtureRecoversTitlesOnly` usa exclusivamente `cache/title-recovery-fixture.db`, si existe, y elimina esa copia al terminar; no abre la biblioteca activa ni consume cuota.

Validación histórica 0.3.3:

- `assembleDebug` y `lintDebug` correctos en la versión 0.3.3; lint conserva avisos no bloqueantes.
- Instalación y apertura en emulador Android.
- Biblioteca y traducciones conservadas al actualizar.
- Menú lateral: apertura, navegación y cierre con Atrás o tocando fuera.
- Grupo Marvel, historial con porcentaje y descarga/traducción real con pausa y reanudación.
- En el Samsung Galaxy S24 FE, el problema con párrafos de puntuación se corrigió y la cola reanudada avanzó a 6/100 capítulos traducidos. Las pruebas de búsqueda usaron resultados controlados; aún no se ha comprobado el recorrido real tras el CAPTCHA.
- Aún no se ha documentado una prueba completa de los 100 capítulos ni una desconexión real de red.

## Vista de la aplicación

![Menú lateral](artifacts/screenshots/menu-lateral.png)
