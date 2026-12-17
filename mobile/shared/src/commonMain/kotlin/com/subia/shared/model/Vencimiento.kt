package com.subia.shared.model

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * Tipos de vencimiento que entiende el servidor. Es un String y no un enum a propósito: si el
 * servidor añade un tipo nuevo, una app antigua debe seguir mostrando la lista (lo trata como
 * [OTRO]) en lugar de fallar al leer el JSON.
 */
object TipoVencimiento {
    const val ITV_COCHE = "ITV_COCHE"
    const val ITV_MOTO = "ITV_MOTO"
    const val DNI = "DNI"
    const val CARNE = "CARNE"
    const val SEGURO = "SEGURO"
    const val IMPUESTO = "IMPUESTO"
    const val GARANTIA = "GARANTIA"
    const val REVISION = "REVISION"
    const val OTRO = "OTRO"
}

const val ESTADO_PENDIENTE = "PENDIENTE"
const val ESTADO_HECHO = "HECHO"

/**
 * Algo que caduca o hay que renovar (ITV, DNI, seguro, garantía...). Claves JSON exactas del
 * contrato de `/api/vencimientos`. Fechas ISO `yyyy-MM-dd` como en [Subscription].
 *
 * @property fecha próximo vencimiento.
 * @property fechaBase matriculación, compra, última revisión... (según el tipo).
 * @property cadaMeses repetición genérica; null = no se repite por meses.
 * @property subscriptionId gasto anual enlazado (seguro, impuesto).
 */
@Serializable
data class Vencimiento(
    val id: Long = 0,
    val tipo: String = TipoVencimiento.OTRO,
    val nombre: String,
    val fecha: String,
    val fechaBase: String? = null,
    val diasAviso: Int = 0,
    val importe: Double? = null,
    val nota: String? = null,
    val estado: String = ESTADO_PENDIENTE,
    val cadaMeses: Int? = null,
    val subscriptionId: Long? = null,
    val fechaHecho: String? = null
) {
    /** [fecha] como fecha, o null si llega mal formada (no debe tirar la lista). */
    val fechaLocal: LocalDate? get() = runCatching { LocalDate.parse(fecha.trim()) }.getOrNull()

    val pendiente: Boolean get() = estado == ESTADO_PENDIENTE

    /** Petición con los mismos datos (para crear el siguiente o reenviar al editar). */
    fun aRequest(): VencimientoRequest =
        VencimientoRequest(tipo, nombre, fecha, fechaBase, diasAviso, importe, nota, cadaMeses, subscriptionId)
}

/**
 * Cuerpo de POST/PUT. SIN valores por defecto: el Json de [com.subia.shared.network.ApiClient]
 * no codifica los defaults y el PUT reemplaza todos estos campos, así que deben viajar siempre
 * (los null también: `explicitNulls` está activo).
 */
@Serializable
data class VencimientoRequest(
    val tipo: String,
    val nombre: String,
    val fecha: String,
    val fechaBase: String?,
    val diasAviso: Int,
    val importe: Double?,
    val nota: String?,
    val cadaMeses: Int?,
    val subscriptionId: Long?
)

/** Cuerpo de `POST /api/vencimientos/{id}/hecho`: cierra el actual y, si hay, crea el siguiente. */
@Serializable
data class MarcarHechoRequest(
    val fechaHecho: String,
    val siguiente: VencimientoRequest?
)

/** Respuesta de `/hecho`: el cerrado y el siguiente creado (o null). */
@Serializable
data class MarcarHechoRespuesta(
    val cerrado: Vencimiento,
    val siguiente: Vencimiento? = null
)
