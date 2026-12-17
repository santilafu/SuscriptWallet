package com.subia.dto.api

import com.subia.model.TipoVencimiento
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import java.math.BigDecimal

/**
 * Alta/edición (POST y PUT) de un vencimiento: todos los campos salvo id, estado y fechaHecho.
 * El PUT reemplaza todos (null = sin valor). Fechas yyyy-MM-dd, parseadas en el controlador
 * (formato malo → 400); el resto de límites se repiten en VencimientoService.validated.
 */
data class VencimientoRequestDto(
    @field:NotNull val tipo: TipoVencimiento,
    @field:NotBlank @field:Size(max = 100) val nombre: String,
    @field:NotBlank val fecha: String,
    val fechaBase: String? = null,
    @field:Min(0) @field:Max(365) val diasAviso: Int,
    @field:PositiveOrZero @field:DecimalMax("999999.99") val importe: BigDecimal? = null,
    @field:Size(max = 500) val nota: String? = null,
    @field:Min(1) @field:Max(1200) val cadaMeses: Int? = null,
    val subscriptionId: Long? = null
)

/** Cuerpo de POST /api/vencimientos/{id}/hecho; `siguiente` lo calcula la app (null = no hay). */
data class VencimientoHechoRequestDto(
    @field:NotBlank val fechaHecho: String,
    @field:Valid val siguiente: VencimientoRequestDto? = null
)
