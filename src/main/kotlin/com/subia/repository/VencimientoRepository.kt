package com.subia.repository

import com.subia.model.Vencimiento
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock

/** Repositorio de [Vencimiento]: todo filtrado por usuario, como SubscriptionRepository. */
interface VencimientoRepository : JpaRepository<Vencimiento, Long> {

    fun findByUserIdOrderByFechaAscIdAsc(userId: Long): List<Vencimiento>

    fun findByIdAndUserId(id: Long, userId: Long): Vencimiento?

    /** Con bloqueo de fila: dos "hecho" simultáneos (doble toque) no crean dos siguientes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findForUpdateByIdAndUserId(id: Long, userId: Long): Vencimiento?

    fun deleteByUserId(userId: Long)
}
