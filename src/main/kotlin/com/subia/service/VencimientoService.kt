package com.subia.service

import com.subia.model.EstadoVencimiento
import com.subia.model.Vencimiento
import com.subia.repository.SubscriptionRepository
import com.subia.repository.VencimientoRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Vencimientos del usuario (V19). Todo va por `userId`, como [SubscriptionService]: no encontrado
 * o ajeno → NoSuchElementException (404); datos no válidos → IllegalArgumentException (400).
 * Las reglas de fechas (cuál es el siguiente) viven solo en la app: aquí se guarda lo que llega.
 */
@Service
@Transactional
class VencimientoService(
    private val repo: VencimientoRepository,
    private val subscriptionRepository: SubscriptionRepository
) {

    /** Pendientes y hechos, por fecha ascendente. */
    fun findAll(userId: Long): List<Vencimiento> = repo.findByUserIdOrderByFechaAscIdAsc(userId)

    fun findById(id: Long, userId: Long): Vencimiento =
        repo.findByIdAndUserId(id, userId) ?: throw NoSuchElementException("Vencimiento $id no encontrado")

    /** Alta: siempre PENDIENTE y sin fecha de hecho, venga lo que venga. */
    fun create(v: Vencimiento, userId: Long): Vencimiento =
        repo.save(checked(v.copy(id = 0, userId = userId, estado = EstadoVencimiento.PENDIENTE, fechaHecho = null), userId))

    /** PUT: reemplaza los campos editables y conserva estado y fecha de hecho. */
    fun update(id: Long, v: Vencimiento, userId: Long): Vencimiento {
        val stored = findById(id, userId)
        return repo.save(checked(v.copy(id = id, userId = userId, estado = stored.estado, fechaHecho = stored.fechaHecho), userId))
    }

    fun delete(id: Long, userId: Long) {
        repo.delete(findById(id, userId))
    }

    /**
     * Cierra el vencimiento (HECHO + [fechaHecho]) y, si llega, crea el [siguiente] PENDIENTE, todo
     * en la misma transacción: si el siguiente no es válido no se cierra nada.
     *
     * @throws IllegalStateException (409) si ya estaba HECHO.
     */
    fun marcarHecho(id: Long, userId: Long, fechaHecho: LocalDate, siguiente: Vencimiento?): Pair<Vencimiento, Vencimiento?> {
        val actual = repo.findForUpdateByIdAndUserId(id, userId)
            ?: throw NoSuchElementException("Vencimiento $id no encontrado")
        check(actual.estado == EstadoVencimiento.PENDIENTE) { "El vencimiento ya está marcado como hecho" }
        requireEnRango(fechaHecho)
        val nuevo = siguiente?.let { create(it, userId) }
        val cerrado = repo.save(actual.copy(estado = EstadoVencimiento.HECHO, fechaHecho = fechaHecho))
        return cerrado to nuevo
    }

    /** [validated] más la propiedad del gasto enlazado. */
    private fun checked(v: Vencimiento, userId: Long): Vencimiento {
        val ok = validated(v)
        ok.subscriptionId?.let {
            require(subscriptionRepository.findByIdAndUserId(it, userId) != null) { "El gasto enlazado no existe" }
        }
        return ok
    }

    companion object {
        val MAX_IMPORTE = BigDecimal("999999.99")
        val FECHA_MIN: LocalDate = LocalDate.of(2000, 1, 1)
        val FECHA_MAX: LocalDate = LocalDate.of(2100, 12, 31)

        private fun requireEnRango(fecha: LocalDate) =
            require(!fecha.isBefore(FECHA_MIN) && !fecha.isAfter(FECHA_MAX)) {
                "Las fechas deben estar entre $FECHA_MIN y $FECHA_MAX"
            }

        /** Valida y normaliza (trim, importe a 2 decimales, nota vacía → null) contra los límites de V19. */
        fun validated(v: Vencimiento): Vencimiento {
            val nombre = v.nombre.trim()
            require(nombre.isNotEmpty()) { "El nombre es obligatorio" }
            require(nombre.length <= 100) { "El nombre no puede superar 100 caracteres" }
            listOfNotNull(v.fecha, v.fechaBase, v.fechaHecho).forEach(::requireEnRango)
            require(v.diasAviso in 0..365) { "Los días de aviso deben estar entre 0 y 365" }
            v.cadaMeses?.let { require(it in 1..1200) { "La repetición debe estar entre 1 y 1200 meses" } }
            val importe = v.importe?.let {
                require(it.signum() >= 0) { "El importe no puede ser negativo" }
                it.setScale(2, RoundingMode.HALF_UP).also { r -> require(r <= MAX_IMPORTE) { "El importe es demasiado alto" } }
            }
            val nota = v.nota?.trim()?.ifEmpty { null }
            require((nota?.length ?: 0) <= 500) { "La nota no puede superar 500 caracteres" }
            return v.copy(nombre = nombre, importe = importe, nota = nota)
        }
    }
}
