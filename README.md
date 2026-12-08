# Recordatorios – Programación Mobile (Actividad 4)

App Android de recordatorios (Kotlin, Jetpack Compose, Material 3). **Versión 4.0.0-rc1 (versionCode 4)**: release candidate con Firebase.

- **Actividad 1–2:** modelo, validaciones, listado/creación/detalle con Navigation Compose y ViewModel + UiState.
- **Actividad 3:** DataStore, Room y repositorio *local-first*.
- **Actividad 4:** Firebase Authentication + Cloud Firestore (BaaS), seguridad, calidad y release firmado.

## Arquitectura

```
Compose (Pantalla) → ViewModel → Repository ─┬→ Room (fuente de verdad local, filtrado por uid)
                                             ├→ DataStore (preferencias)
                                             ├→ AuthRepository → Firebase Auth   (sesión)
                                             └→ FuenteRemota   → Cloud Firestore (users/{uid}/reminders/{clientId})
```

- **Firebase solo existe en la capa de datos** (`data/auth/AuthRepositoryFirebase`, `data/remote/FuenteRemotaFirestore`, `data/ContenedorApp`). Ningún `@Composable` ni ViewModel importa tipos de Firebase.
- Los errores del proveedor se traducen a `ResultadoRemoto` / `ResultadoAuth` / `EstadoSesion`; la interfaz solo ve estados (cargando, éxito, error, sin conexión).
- Modelos separados: `Recordatorio` (dominio), `RecordatorioEntity` (Room, con `owner_uid`), `RecordatorioDto` (servicio), con mapeos explícitos.

## Firestore

- Ruta: `users/{uid}/reminders/{reminderId}`; el id del documento es el `clientId` (UUID estable). Escribir con `set` es un *upsert* idempotente: reintentar nunca duplica.
- Lecturas con `Source.SERVER` y caché de Firestore en memoria (el almacenamiento local es Room).
- Reglas: `firestore.rules` (solo el dueño lee/escribe; validación de campos; todo lo demás cerrado). Publicar con la consola de Firebase o `firebase deploy --only firestore:rules`.
- Flavor `dev` usa `users_dev/...`; flavor `prod` usa `users/...`.

## Autenticación

Email y contraseña con Firebase Auth. Estados: verificando, sin sesión (con aviso si la sesión dejó de ser válida), activa. Al abrir la app se revalida la sesión (`reload`); sin conexión se conserva.
- **Autenticación** (quién sos): Firebase Auth. **Autorización** (qué podés leer/escribir): reglas de Firestore. **Protección local**: `allowBackup=false`, consultas de Room siempre con `uid`, caché de Firestore en memoria, sin contraseñas ni tokens en preferencias (los gestiona el SDK).
- Al cerrar sesión se borra de Room la copia sincronizada de esa cuenta y se conserva lo pendiente (se envía al volver a entrar con esa cuenta). Otra cuenta nunca ve datos ajenos.

## Compilar y ejecutar

1. Abrir en Android Studio (JDK 17, SDK 35) y copiar tu `google-services.json` a `app/` (ver `app/google-services.json.README.md`).
2. Variantes: `devDebug` (herramientas de prueba: fallos simulados, prueba de acceso a otra cuenta) y `prodRelease`.
3. Tests unitarios: `./gradlew testDevDebugUnitTest` (o ejecutar la carpeta `app/src/test` desde Android Studio).

## Release firmado

`keystore.properties` (no se sube a Git; ver `keystore.properties.example`) o variables de entorno `RECORDATORIOS_STORE_FILE`, `_STORE_PASSWORD`, `_KEY_ALIAS`, `_KEY_PASSWORD`.
Generar: *Build > Generate Signed App Bundle / APK* con la variante `prodRelease` (AAB y APK).
