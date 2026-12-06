# App móvil del Ayuntamiento (Android)

Aplicación Android nativa (Kotlin) para consultar noticias, avisos y agenda del ayuntamiento y enviar incidencias.

## Funciones
- **Noticias, Avisos y Agenda** de la web (con caché sin conexión).
- **Incidencias**: iniciar sesión con la cuenta de la web, enviar incidencias/sugerencias (departamento y urgencia) y ver las enviadas.
- **Widget configurable** en la pantalla de inicio: cada usuario elige qué datos muestra (avisos, noticias, agenda o sus incidencias), cuántos elementos, el aspecto y si lleva resumen. Se actualiza cada 30 minutos o con el icono ⟳ de la cabecera. Tocar el widget abre la app.
- **Notificaciones** cuando hay avisos nuevos marcados «Enviar a la app móvil» (comprobación en segundo plano cada ~15 min, sin Firebase).
- **Aviso de versión nueva**: al abrir la app consulta las *Releases* de este repositorio y permite descargar el APK.

## Servidor
Usa la API `api/movil.php` de la web (versión ≥ 1.4.0). La dirección por defecto está en `app/build.gradle.kts` (`SERVIDOR`) y se puede cambiar en Ajustes de la app.

## Publicar una versión
1. En GitHub: **Actions → Compilar y publicar la app → Run workflow** e indica la versión (por ejemplo `1.0.0`), **o** crea una etiqueta `v1.0.0`.
2. El flujo compila el APK firmado y lo publica en **Releases**.
3. Los móviles con la app instalada avisarán de la versión nueva al abrirla.

> La firma (`firma/ayuntamiento.jks`, contraseña `ayuntamiento`) está en el repositorio para que todas las versiones se firmen igual y puedan actualizarse unas sobre otras. Si la app llegara a publicarse en una tienda, genera una clave propia y no la subas.

## Instalar
Descarga el `.apk` de la última Release y ábrelo en el móvil (hay que permitir «instalar apps de origen desconocido» para el navegador).
