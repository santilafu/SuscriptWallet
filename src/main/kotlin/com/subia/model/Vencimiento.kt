package com.subia.model

import jakarta.persistence.*
import java.math.BigDecimal
import java.time.LocalDate

/** Qué caduca. Las reglas de la fecha siguiente de cada tipo viven en la app (módulo shared). */
enum class TipoVencimiento { ITV_COCHE, ITV_MOTO, DNI, CARNE, SEGURO, IMPUESTO, GARANTIA, REVISION, OTRO }

/** PENDIENTE hasta que el usuario lo marca como hecho (VENCIDO/PRÓXIMO se derivan en la app). */
enum class EstadoVencimiento { PENDIENTE, HECHO }

/**
 * Fecha que caduca y hay que renovar (ITV, DNI, seguro…), tabla `vencimientos` (V19).
 * Validación en [com.subia.service.VencimientoService.validated].
 */
@Entity
@Table(name = "vencimientos")
data class Vencimiento(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "user_id")
    val userId: Long? = null,

    @Enumerated(EnumType.STRING)
    val tipo: TipoVencimiento,

    val nombre: String,

    /** Próximo vencimiento. */
    val fecha: LocalDate,

    /** Matriculación, compra, última revisión… (opcional). */
    @Column(name = "fecha_base")
    val fechaBase: LocalDate? = null,

    @Column(name = "dias_aviso")
    val diasAviso: Int,

    val importe: BigDecimal? = null,

    val nota: String? = null,

    @Enumerated(EnumType.STRING)
    val estado: EstadoVencimiento = EstadoVencimiento.PENDIENTE,

    /** Repetición genérica en meses; null = no se repite por meses. */
    @Column(name = "cada_meses")
    val cadaMeses: Int? = null,

    /** Gasto anual enlazado (seguro, impuesto). La BD lo pone a null si se borra el gasto. */
    @Column(name = "subscription_id")
    val subscriptionId: Long? = null,

    @Column(name = "fecha_hecho")
    val fechaHecho: LocalDate? = null
)
