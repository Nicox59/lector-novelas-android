# Lector de novelas para Android

Aplicación personal para organizar novelas chinas, traducirlas al inglés y leer capítulos guardados sin conexión.

## Funciones

- Menú lateral oculto con Inicio, Libros, Historial y Explorar.
- Dashboard con última lectura, avance y estado de las descargas.
- Biblioteca con grupos; cada libro puede pertenecer a varios.
- Títulos en inglés con el título chino original como subtítulo.
- Historial por capítulo con posición, porcentaje y fecha.
- Cola para descargar y traducir los primeros 100 capítulos, con pausa y reanudación.
- Traducción local mediante Google ML Kit y almacenamiento SQLite.
- Búsqueda en inglés o chino mediante el navegador integrado de la fuente; los resultados se presentan con títulos traducidos al inglés y el original en chino.
- Sugerencias por temas detectados en los títulos de la biblioteca.

## Instalar

Descarga el APK de la [versión 0.3.3](https://github.com/Nicox59/lector-novelas-android/releases/tag/v0.3.3). Es una compilación de depuración para pruebas personales.

El modelo de traducción necesita una descarga inicial por internet. Los capítulos y traducciones guardados quedan disponibles localmente. El sistema Android puede demorar los trabajos en segundo plano.

## Compilar

Requisitos: JDK 17 o posterior compatible con Gradle, Android SDK Platform 35 y conexión para obtener las dependencias.

1. Clona el repositorio.
2. Crea `local.properties` indicando tu SDK: `sdk.dir=C:/ruta/al/Android/Sdk`.
3. Configura `JAVA_HOME` y ejecuta:

```powershell
.\gradlew.bat assembleDebug lintDebug
```

El APK se genera en `app/build/outputs/apk/debug/app-debug.apk`.

## Fuentes y límites actuales

La integración de 69shuba devolvió HTTP 403 en el entorno probado. xszj.org se admite como fuente alternativa explícita; las ediciones y la numeración pueden diferir. Los capítulos paginados de esa fuente se reúnen antes de guardarse.

La búsqueda puede pedir CAPTCHA, que completa el usuario. No se ha verificado el recorrido completo de búsqueda después de esa verificación. Las recomendaciones son búsquedas por coincidencias temáticas en títulos, no un modelo personalizado.

La traducción es automática y su calidad varía, especialmente en nombres propios. La cola conserva cada capítulo terminado y puede retomarse tras un error. La consulta diaria actualiza el catálogo; no descarga automáticamente capítulos nuevos posteriores al lote solicitado ni envía avisos.

El proyecto y el APK no incluyen novelas ni la biblioteca del dispositivo. No se publican credenciales, rutas de SDK, bases de datos ni claves de firma locales.

## Verificación

- `assembleDebug` y `lintDebug` correctos en la versión 0.3.3; lint conserva avisos no bloqueantes.
- Instalación y apertura en emulador Android.
- Biblioteca y traducciones conservadas al actualizar.
- Menú lateral: apertura, navegación y cierre con Atrás o tocando fuera.
- Grupo Marvel, historial con porcentaje y descarga/traducción real con pausa y reanudación.
- En el Samsung Galaxy S24 FE, el problema con párrafos de puntuación se corrigió y la cola reanudada avanzó a 6/100 capítulos traducidos. Las pruebas de búsqueda usaron resultados controlados; aún no se ha comprobado el recorrido real tras el CAPTCHA.
- Aún no se ha documentado una prueba completa de los 100 capítulos ni una desconexión real de red.

## Vista de la aplicación

![Menú lateral](artifacts/screenshots/menu-lateral.png)
