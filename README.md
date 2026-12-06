# Recordatorios – Programación Mobile (Actividad 3)

App Android de recordatorios (Kotlin, Jetpack Compose, Material 3). Versión 3.0: persistencia local y servicios.

- **Actividad 1:** modelo, validaciones y datos simulados.
- **Actividad 2:** listado, creación y detalle con Navigation Compose, ViewModel + UiState + StateFlow.
- **Actividad 3:** Preferences DataStore, Room, repositorio *local-first* y Retrofit + OkHttp.

## Configurar, compilar y ejecutar

1. Abrir la carpeta en Android Studio (JDK 17, Android SDK 35) y esperar el *Gradle Sync*.
2. Copiar `local.properties.example` a `local.properties` (ese archivo no se sube a Git) y completar:
   ```
   API_BASE_URL=https://api.ejemplo.com/
   USAR_SERVIDOR_SIMULADO=true
   ```
   - `USAR_SERVIDOR_SIMULADO=true` (por defecto): la app usa un servidor simulado interno (interceptor de OkHttp) y no necesita red ni claves.
   - `false`: usa `API_BASE_URL` como servicio REST real (debe terminar en `/`). No hay claves ni secretos en el código.
3. Ejecutar `app` en un dispositivo o emulador (minSdk 26). Tests unitarios: `./gradlew test`.

## Arquitectura de datos

```
Compose (Pantalla) → ViewModel → Repository ─┬→ Room (DAO, fuente de verdad) ← Entity
                                             ├→ DataStore (preferencias de usuario)
                                             └→ Retrofit + OkHttp → servicio remoto (DTO)
```

- Modelos separados: `Recordatorio` (dominio), `RecordatorioEntity` (Room), `RecordatorioDto` (red), con mapeos explícitos en `data/Mapeos.kt`.
- La interfaz solo habla con el ViewModel; el ViewModel solo con el repositorio.

### Preferences DataStore
Una única instancia (`dataStorePreferencias`), claves tipadas, modelo propio `PreferenciasUsuario` (tema, mostrar completados, orden, filtro de prioridad), lectura por `Flow`, escritura con funciones `suspend`. Valores ausentes, desconocidos o error de lectura (`IOException`) → valores predeterminados.

### Room
Entidad `recordatorios`, DAO con consultas `Flow` (listado, por id, filtrado, por categoría, contadores), una sola base de datos (`RecordatoriosDatabase.obtener`), esquema exportado en `app/schemas`.

### Local-first
Todo cambio se guarda primero en Room con estado `PENDING` / `PENDING_DELETE` y se sincroniza después (al guardar, al volver la red, o con el botón de refrescar).
- Sin duplicados: cada registro nace con un `clientId` (UUID) único; el servicio es idempotente por `clientId`; el *pull* une por `clientId`/`remoteId`; solo hay una sincronización a la vez (`Mutex`).
- Si el registro cambia mientras se envía, queda `PENDING` y se vuelve a enviar.
- Errores: sin conexión no consume reintentos; 5xx/timeout reintentan (máx. 5); 4xx pasa a `ERROR` y se reintenta solo a mano. Los datos locales nunca se pierden por un fallo remoto.

## Probar a mano (pantalla Ajustes → simulación de red)
1. Cambiar tema/orden/ocultar completados → cerrar la app del todo → reabrir: se conservan.
2. Modo "Sin conexión" → crear recordatorios: aparecen como *Pendiente de sincronizar*.
3. Volver a "Normal" → sincroniza: pasan a *Sincronizado* sin duplicados (ver contador en Ajustes).
4. Marcar completado / eliminar desde el detalle; cerrar y reabrir.
5. Modos 500, timeout y 400: se informa el error y se conservan los datos.
