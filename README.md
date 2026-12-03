# Recordatorios – Actividad 1 (Programación Mobile)

Primera versión de la app de recordatorios contextuales: modelo en Kotlin, validaciones, datos simulados y pantalla inicial con Jetpack Compose + Material 3.

## Estructura

```
app/src/main/java/com/teclab/recordatorios/
├── MainActivity.kt                 # Punto de entrada, setContent { ... }
├── model/Modelos.kt                # data classes (Recordatorio, Categoria, Ubicacion) y sealed (Prioridad, EstadoRecordatorio)
├── model/Validacion.kt             # ValidadorRecordatorio + ResultadoValidacion (sealed)
├── data/DatosSimulados.kt          # List, Set, Map + filtros
└── ui/
    ├── PantallaRecordatorios.kt    # Pantalla inicial (Scaffold, filtros, LazyColumn, Cards)
    └── theme/Theme.kt              # Tema Material 3
app/src/test/.../ValidacionTest.kt  # Pruebas unitarias de reglas y filtros
```

## Correspondencia con las consignas

| Consigna | Dónde |
|---|---|
| 1. Proyecto Kotlin + Compose, Gradle, SDK, dependencias | `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml` |
| 2. data classes inmutables y sealed classes | `model/Modelos.kt`, `model/Validacion.kt` |
| 3. List, Set, Map (categorías sin repetir, filtros, etiqueta/color por categoría) | `data/DatosSimulados.kt` |
| 4. Pantalla con título, categoría, prioridad y estado | `ui/PantallaRecordatorios.kt` |
| 5. Ejecución en emulador/dispositivo | ver abajo |

## Cómo ejecutarlo

1. Android Studio (Ladybug o más nuevo) → **File > Open** → elegir la carpeta `Recordatorios`.
2. Esperar la sincronización de Gradle (descarga Gradle 8.9 y las dependencias; necesita internet).
3. Si pide instalar el SDK 35: **Tools > SDK Manager** → Android 15 (API 35) → Apply.
4. **Tools > Device Manager** → crear un dispositivo (ej. Pixel 8, API 35) o conectar un celular con depuración USB.
5. Botón **Run ▶** (`app`).
6. Opcional: `./gradlew test` o click derecho en `ValidacionTest` > Run.

## Reglas de validación

1. Título no vacío y de hasta 60 caracteres.
2. Descripción (opcional) de hasta 200 caracteres.
3. La categoría debe estar en el Set de categorías permitidas.
4. Un recordatorio pendiente no puede tener fecha límite pasada.
5. Un recordatorio postergado debe tener una nueva fecha futura.
6. Ubicación (opcional) con latitud en [-90, 90] y longitud en [-180, 180].

## Registro de problemas (completar al ejecutar)

| # | Etapa (sync / compilación / instalación / ejecución) | Problema | Corrección | Verificación |
|---|---|---|---|---|
| | | | | |
