# Peke for Jellyfin 0.3.0

## English

### Updates

On GitHub builds, grown-ups can choose Stable (default), Beta (including release candidates) or Development in Settings → About. Switching channels never installs an older version.

### Rules and stats on the TV

Enter the parent code and choose a kid to change their time limits, autoplay or search permission. You can see today's viewing time for everyone on this TV. Weekly stats, breaks and the option to autoplay without an episode limit depend on the features your Jellyfin Kids plugin provides.

**An episode limit of three now means three episodes in total.** The first one counts. Pausing, seeking and pressing Next don't start a new count. An unlimited episode count doesn't grant extra screen time.

### Playback and profiles

- Fix audio format selection and report the channel limit when ExoPlayer needs video transcoding.
- Include the live stream ID when playing a TV channel directly through Jellyfin.
- On Android 10 and later, prefer the resolution reported by hardware decoders when available.
- Keep background requests and suggestions separate for each server and child.
- Remove catalog deletion from Peke. No media is removed from Jellyfin. Live TV and its guide remain available without DVR controls.

**Requirements:** Android TV, Google TV or Fire TV running Android 6 or later, Jellyfin 12.x and Jellyfin Kids 0.0.7.0 or later. To update a GitHub installation, install the matching release APK over the existing app without uninstalling it.

## Español

### Actualizaciones

En las versiones de GitHub, los adultos pueden elegir Estable (predeterminado), Beta (incluye candidatas) o Desarrollo en Ajustes → Acerca de. Cambiar de canal no instala versiones anteriores.

### Normas y estadísticas en la tele

Introduce el código parental y elige a un niño para cambiar sus límites de tiempo, la reproducción automática o el permiso de búsqueda. Puedes consultar cuánto ha visto hoy cada niño de esta tele. Las estadísticas semanales, los descansos y la opción de reproducir episodios sin límite dependen de las funciones del plugin Jellyfin Kids.

**Un límite de tres episodios ahora significa tres en total.** El primero cuenta. Pausar, avanzar o pulsar Siguiente no reinicia la cuenta. Quitar el límite de episodios no concede más tiempo de pantalla.

### Reproducción y perfiles

- Se corrige la selección del formato de audio y se indica el límite de canales cuando ExoPlayer necesita transcodificar vídeo.
- La reproducción directa de canales a través de Jellyfin conserva el identificador de la emisión.
- En Android 10 o posterior, Peke da prioridad a la resolución que indican los decodificadores por hardware cuando está disponible.
- Las consultas en segundo plano y las sugerencias se mantienen separadas por servidor y perfil infantil.
- Peke ya no permite borrar contenido del catálogo. No se elimina ningún archivo de Jellyfin. Se mantienen la TV en directo y su guía, sin controles de grabación.

**Requisitos:** Android TV, Google TV o Fire TV con Android 6 o posterior, Jellyfin 12.x y Jellyfin Kids 0.0.7.0 o posterior. Si instalaste Peke desde GitHub, instala el APK de la misma arquitectura sobre la versión anterior sin desinstalarla.
