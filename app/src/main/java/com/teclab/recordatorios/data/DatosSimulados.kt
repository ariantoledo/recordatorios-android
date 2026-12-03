package com.teclab.recordatorios.data

import com.teclab.recordatorios.model.Categoria
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.EtiquetaCategoria
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.Recordatorio
import com.teclab.recordatorios.model.Ubicacion
import java.time.LocalDate
import kotlin.reflect.KClass

// ---------- Categorías: Set (sin repetidos) ----------

val Trabajo = Categoria("trabajo", "Trabajo")
val Estudio = Categoria("estudio", "Estudio")
val Hogar = Categoria("hogar", "Hogar")
val Salud = Categoria("salud", "Salud")

/**
 * Se cargan a propósito con "Trabajo" repetida: al ser un Set (y Categoria una data class),
 * el duplicado se descarta y quedan 4 categorías.
 */
val categorias: Set<Categoria> = setOf(Trabajo, Estudio, Hogar, Salud, Trabajo)

// ---------- Etiqueta/color por categoría: Map ----------

val etiquetasPorCategoria: Map<Categoria, EtiquetaCategoria> = mapOf(
    Trabajo to EtiquetaCategoria("Trabajo", 0xFF3F51B5),
    Estudio to EtiquetaCategoria("Estudio", 0xFF00897B),
    Hogar to EtiquetaCategoria("Hogar", 0xFFF57C00),
    Salud to EtiquetaCategoria("Salud", 0xFFD81B60)
)

val prioridades: List<Prioridad> = listOf(Prioridad.Baja, Prioridad.Media, Prioridad.Alta)

// ---------- Recordatorios simulados: List ----------

fun recordatoriosSimulados(hoy: LocalDate = LocalDate.now()): List<Recordatorio> = listOf(
    Recordatorio(
        id = 1,
        titulo = "Entregar informe mensual",
        categoria = Trabajo,
        prioridad = Prioridad.Alta,
        descripcion = "Enviar el informe de ventas al área de gestión.",
        fechaLimite = hoy.plusDays(2)
    ),
    Recordatorio(
        id = 2,
        titulo = "Estudiar Módulo 1 de Programación Mobile",
        categoria = Estudio,
        prioridad = Prioridad.Media,
        fechaLimite = hoy.plusDays(5)
    ),
    Recordatorio(
        id = 3,
        titulo = "Comprar artículos de limpieza",
        categoria = Hogar,
        prioridad = Prioridad.Baja,
        ubicacion = Ubicacion("Supermercado", -37.2636, -56.9733)
    ),
    Recordatorio(
        id = 4,
        titulo = "Turno con el odontólogo",
        categoria = Salud,
        prioridad = Prioridad.Alta,
        estado = EstadoRecordatorio.Postergado(hasta = hoy.plusDays(7)),
        descripcion = "Reprogramado por cambio de horario."
    ),
    Recordatorio(
        id = 5,
        titulo = "Pagar expensas",
        categoria = Hogar,
        prioridad = Prioridad.Media,
        estado = EstadoRecordatorio.Completado,
        fechaLimite = hoy.minusDays(1)
    ),
    Recordatorio(
        id = 6,
        titulo = "Reunión de equipo",
        categoria = Trabajo,
        prioridad = Prioridad.Media,
        fechaLimite = hoy.plusDays(1),
        ubicacion = Ubicacion("Oficina central", -37.2600, -56.9700)
    ),
    Recordatorio(
        id = 7,
        titulo = "Subir la Actividad 1 al campus",
        categoria = Estudio,
        prioridad = Prioridad.Alta,
        estado = EstadoRecordatorio.Completado
    )
)

// ---------- Filtros y agrupaciones ----------

fun List<Recordatorio>.filtrarPorEstado(tipo: KClass<out EstadoRecordatorio>): List<Recordatorio> =
    filter { it.estado::class == tipo }

fun List<Recordatorio>.filtrarPorPrioridad(prioridad: Prioridad): List<Recordatorio> =
    filter { it.prioridad == prioridad }

fun List<Recordatorio>.agruparPorCategoria(): Map<Categoria, List<Recordatorio>> =
    groupBy { it.categoria }
