package com.subia.shared.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Reglas de fechas de los vencimientos. Funciones puras (sin reloj): "hoy" y las fechas llegan
 * por parámetro. El servidor no calcula nada: la app decide la próxima fecha y la envía.
 *
 * Los meses se suman con `plus(n, MONTH)` de kotlinx-datetime, que ajusta al fin de mes
 * (31 de enero + 1 mes = 28 o 29 de febrero) y siempre desde el ancla, para no ir perdiendo días.
 */

/** Estado que ve el usuario en la lista (chip de color + texto). */
enum class EstadoVencimiento { VENCIDO, PROXIMO, AL_DIA }

/** Días después del vencimiento en los que aún se lanza el aviso "del día" (recupera días sin aviso). */
const val DIAS_RECUPERACION_AVISO = 7

private const val MESES_ANIO = 12
private const val MESES_GARANTIA = 36
private const val PRIMERA_ITV_ANIOS = 4

/**
 * Próxima ITV de la serie anclada en la matriculación: coche a los 4, 6, 8 y 10 años y desde
 * ahí cada año; moto a los 4, 6, 8... (cada 2 años). Devuelve la primera de la serie que sea
 * `>= desde` (al crear) o `> desde` si [estricto] (al marcar hecha).
 *
 * shortcut: la ley cuenta la siguiente desde la inspección cuando se pasa tarde; aquí la serie va
 * anclada en la matriculación. Si hiciera falta, guardar la fecha de la última ITV en fechaBase.
 */
fun proximaItv(tipo: String, matriculacion: LocalDate, desde: LocalDate, estricto: Boolean): LocalDate {
    var anios = PRIMERA_ITV_ANIOS
    while (true) {
        val fecha = matriculacion.plus(anios * MESES_ANIO, DateTimeUnit.MONTH)
        if (if (estricto) fecha > desde else fecha >= desde) return fecha
        anios += if (tipo == TipoVencimiento.ITV_COCHE && anios >= 10) 1 else 2
    }
}

/** Fin de la garantía legal: compra + 36 meses. */
fun fechaGarantia(compra: LocalDate): LocalDate = compra.plus(MESES_GARANTIA, DateTimeUnit.MONTH)

/** Día 1 de la próxima vez que llega el [mes] (1..12): este año si aún no ha pasado, si no el siguiente. */
fun primeroDelMes(mes: Int, hoy: LocalDate): LocalDate {
    val esteAnio = LocalDate(hoy.year, mes, 1)
    return if (esteAnio >= hoy) esteAnio else LocalDate(hoy.year + 1, mes, 1)
}

/**
 * Fecha del siguiente vencimiento al marcar [v] como hecho en [fechaHecho], o null si no hay
 * siguiente automático: DNI y carné piden la nueva fecha de caducidad, la garantía termina y un
 * "otro" sin repetición se cierra.
 */
fun siguienteFecha(v: Vencimiento, fechaHecho: LocalDate): LocalDate? {
    val fecha = v.fechaLocal ?: return null
    val base = v.fechaBase?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }
    return when (v.tipo) {
        TipoVencimiento.ITV_COCHE, TipoVencimiento.ITV_MOTO ->
            if (base != null) proximaItv(v.tipo, base, maxOf(fechaHecho, fecha), estricto = true)
            // Sin matriculación no se sabe en qué tramo está: coche cada año (lo conservador), moto cada 2.
            else fechaHecho.plus(if (v.tipo == TipoVencimiento.ITV_COCHE) 12 else 24, DateTimeUnit.MONTH)
        TipoVencimiento.DNI, TipoVencimiento.CARNE, TipoVencimiento.GARANTIA -> null
        TipoVencimiento.SEGURO, TipoVencimiento.IMPUESTO ->
            fecha.plus(v.cadaMeses ?: MESES_ANIO, DateTimeUnit.MONTH)
        TipoVencimiento.REVISION -> fechaHecho.plus(v.cadaMeses ?: MESES_ANIO, DateTimeUnit.MONTH)
        else -> {
            val cada = v.cadaMeses?.takeIf { it > 0 } ?: return null
            var n = 1
            var siguiente = fecha.plus(cada, DateTimeUnit.MONTH)
            while (siguiente <= fechaHecho) siguiente = fecha.plus(cada * ++n, DateTimeUnit.MONTH)
            siguiente
        }
    }
}

/** Días de [hoy] a [fecha] (negativo si ya pasó). */
fun diasHasta(fecha: LocalDate, hoy: LocalDate): Int = hoy.daysUntil(fecha)

/** VENCIDO si la fecha ya pasó; PROXIMO si cae dentro de sus días de aviso; AL_DIA si no. */
fun estadoVisible(v: Vencimiento, hoy: LocalDate): EstadoVencimiento {
    val fecha = v.fechaLocal ?: return EstadoVencimiento.AL_DIA
    return when {
        fecha < hoy -> EstadoVencimiento.VENCIDO
        fecha <= hoy.plus(v.diasAviso, DateTimeUnit.DAY) -> EstadoVencimiento.PROXIMO
        else -> EstadoVencimiento.AL_DIA
    }
}

/** PREVIO: dentro de los días de aviso. DIA: el día del vencimiento (o hasta 7 días después). */
enum class TipoAvisoVencimiento { PREVIO, DIA }

/** Aviso de vencimiento que toca mostrar hoy. [dias] = días hasta [fecha] (negativo si se recupera tarde). */
data class AvisoVencimiento(
    val vencimiento: Vencimiento,
    val tipo: TipoAvisoVencimiento,
    val fecha: LocalDate,
    val dias: Int
) {
    /** "VENC_PREVIO:id@fecha" / "VENC_DIA:id@fecha": un aviso de cada clase por vencimiento y fecha. */
    val clave: String get() = "VENC_${tipo.name}:${vencimiento.id}@$fecha"
}

/**
 * Avisos de vencimientos que tocan hoy, sin los de [yaAvisados]. Por cada PENDIENTE:
 * - "del día" si hoy ∈ [fecha, fecha + 7]: recupera los días en que el aviso no corrió;
 * - si no, "previo" si hoy ∈ [fecha − diasAviso, fecha). Ya en el día no se lanza el previo.
 */
fun avisosVencimientos(lista: List<Vencimiento>, hoy: LocalDate, yaAvisados: Set<String>): List<AvisoVencimiento> =
    lista.asSequence()
        .filter { it.pendiente }
        .mapNotNull { v ->
            val fecha = v.fechaLocal ?: return@mapNotNull null
            val tipo = when {
                hoy >= fecha && hoy <= fecha.plus(DIAS_RECUPERACION_AVISO, DateTimeUnit.DAY) -> TipoAvisoVencimiento.DIA
                hoy < fecha && hoy >= fecha.minus(v.diasAviso.coerceAtLeast(0), DateTimeUnit.DAY) && v.diasAviso > 0 ->
                    TipoAvisoVencimiento.PREVIO
                else -> return@mapNotNull null
            }
            AvisoVencimiento(v, tipo, fecha, diasHasta(fecha, hoy))
        }
        .filter { it.clave !in yaAvisados }
        .sortedWith(compareBy<AvisoVencimiento> { it.fecha }.thenBy { it.vencimiento.nombre.lowercase() })
        .toList()
