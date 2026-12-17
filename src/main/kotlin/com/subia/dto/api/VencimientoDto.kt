package com.subia.dto.api

import java.math.BigDecimal

/** Vencimiento en la API; fechas como "yyyy-MM-dd". Contrato compartido con la app Android. */
data class VencimientoDto(
    val id: Long,
    val tipo: String,
    val nombre: String,
    val fecha: String,
    val fechaBase: String?,
    val diasAviso: Int,
    val importe: BigDecimal?,
    val nota: String?,
    val estado: String,
    val cadaMeses: Int?,
    val subscriptionId: Long?,
    val fechaHecho: String?
)

/** Respuesta de POST /api/vencimientos/{id}/hecho. */
data class VencimientoHechoDto(
    val cerrado: VencimientoDto,
    val siguiente: VencimientoDto?
)
