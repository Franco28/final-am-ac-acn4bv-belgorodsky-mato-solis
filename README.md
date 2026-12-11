# HidrateAPP

HidrateAPP es una aplicación Android para llevar un registro diario del agua que tomamos. La hicimos como trabajo final de Aplicaciones Móviles, en segundo año de Analista de Sistemas.

La idea es poder anotar cada vaso durante el día y ver cuánto falta para llegar a una meta personal.

## Qué se puede hacer

- Registrar agua con botones de 250, 500 y 750 ml, o ingresar otra cantidad.
- Ver el total del día, el progreso de la meta y los registros cargados.
- Borrar un registro si se anotó por error.
- Cambiar la meta diaria, que viene configurada en 2000 ml.
- Activar recordatorios cada 30 minutos o cada una hora.
- Consultar información sobre el agua. Esta sección intenta cargar el artículo de Wikipedia y muestra un texto alternativo si no hay conexión.

Los registros se guardan en una base SQLite en el teléfono. La meta y las opciones de recordatorio se guardan en las preferencias de la app.

## Tecnologías

- Java
- Android SDK y vistas XML
- SQLite
- SharedPreferences
- OkHttp para cargar la información de Wikipedia
- Firebase Analytics

## Para abrir el proyecto

1. Abrir la carpeta del proyecto desde Android Studio.
2. Esperar a que termine la sincronización de Gradle.
3. Conectar un teléfono o iniciar un emulador.
4. Ejecutar la configuración `app`.

El proyecto usa Java 11, tiene mínimo Android 7.0 (API 24) y compila con Android SDK 37.

Para compilar con Firebase, el archivo `google-services.json` tiene que estar dentro de la carpeta `app/`. Ese archivo se descarga desde la configuración del proyecto en Firebase.

## Organización

- `app/src/main/java/com/lms/hidratateapp/`: actividades, registro de agua, base de datos y recordatorios.
- `app/src/main/res/layout/`: pantallas y filas del historial.
- `app/src/main/res/values/`: textos, colores y dimensiones.
- `app/src/main/res/raw/`: sonidos usados al agregar o borrar un registro.

## Integrantes

Belgorodsky, Mato y Solís.
