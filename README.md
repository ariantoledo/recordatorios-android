# Recordatorios – Programación Mobile

App Android de recordatorios contextuales (Kotlin, Jetpack Compose, Material 3).

- **Actividad 1:** modelo (data classes y sealed classes), validaciones, datos simulados y primera pantalla.
- **Actividad 2:** listado, creación y detalle con Navigation Compose, ViewModel + UiState + StateFlow y repositorio en memoria.

## Arquitectura (Actividad 2)

```
app/src/main/java/com/teclab/recordatorios/
├── MainActivity.kt                    # setContent { AppNavHost(...) }
├── RecordatoriosApp.kt                # Application: crea el repositorio en memoria
├── model/                             # Modelo y reglas (Actividad 1) + ValidacionFormulario.kt
├── data/
│   ├── RecordatoriosRepository.kt     # Interfaz del repositorio + ControlSimulacion
│   ├── RecordatoriosRepositoryEnMemoria.kt
│   └── DatosSimulados.kt              # List, Set, Map y filtros
├── navigation/Navegacion.kt           # Rutas tipadas + NavHost
└── ui/
    ├── PantallaRecordatorios.kt       # PantallaListado
    ├── PantallaCrearRecordatorio.kt   # PantallaCrear (formulario)
    ├── PantallaDetalleRecordatorio.kt # PantallaDetalle
    ├── components/                    # TarjetaRecordatorio, EstadosPantalla, CamposFormulario
    ├── viewmodel/                     # ListaViewModel, CrearViewModel, DetalleViewModel (+ UiState)
    └── theme/Theme.kt
```

Flujo de datos: `Pantalla (Composable) → eventos (lambdas) → ViewModel → Repositorio (interfaz)` y de vuelta
`Repositorio → ViewModel (MutableStateFlow privado) → StateFlow de solo lectura → collectAsStateWithLifecycle → Pantalla`.

## Rutas

| Ruta | Tipo | Argumentos |
|---|---|---|
| `ListaRoute` | object (destino inicial) | ninguno |
| `CrearRoute` | object | ninguno |
| `DetalleRoute(id: Int)` | data class | `id` del recordatorio |

## Simulación de estados

Menú ⋮ de la barra superior del listado: **Datos de ejemplo**, **Simular lista vacía**, **Simular error de carga**
(falla una vez y se recupera con *Reintentar*) y **Simular error al guardar** (el próximo guardado falla una vez).

## Cómo ejecutarlo

1. Android Studio → **File > Open** → carpeta del proyecto (la que contiene `settings.gradle.kts`).
2. Esperar la sincronización de Gradle.
3. Elegir dispositivo (emulador o celular con depuración USB) y **Run ▶**.
4. Pruebas unitarias: `./gradlew test`.

## Registro de problemas (completar al ejecutar)

| # | Etapa | Problema | Corrección | Verificación |
|---|---|---|---|---|
| | | | | |
