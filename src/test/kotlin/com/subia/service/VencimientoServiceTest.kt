package com.subia.service

import com.subia.model.BillingCycle
import com.subia.model.Category
import com.subia.model.EstadoVencimiento
import com.subia.model.Subscription
import com.subia.model.TipoVencimiento
import com.subia.model.Vencimiento
import com.subia.repository.SubscriptionRepository
import com.subia.repository.VencimientoRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate

class VencimientoServiceTest {

    private val repo = mockk<VencimientoRepository>()
    private val subs = mockk<SubscriptionRepository>()
    private val service = VencimientoService(repo, subs)

    private fun v(
        nombre: String = "ITV Golf", fecha: String = "2027-03-10", diasAviso: Int = 30,
        importe: String? = null, cadaMeses: Int? = null, subscriptionId: Long? = null
    ) = Vencimiento(
        tipo = TipoVencimiento.ITV_COCHE, nombre = nombre, fecha = LocalDate.parse(fecha),
        diasAviso = diasAviso, importe = importe?.let(::BigDecimal), cadaMeses = cadaMeses,
        subscriptionId = subscriptionId
    )

    private fun gasto(userId: Long) = Subscription(
        id = 5, name = "Seguro coche", price = BigDecimal("300"), billingCycle = BillingCycle.YEARLY,
        renewalDate = LocalDate.parse("2027-01-01"), category = Category(id = 1, name = "Seguros"), userId = userId
    )

    @Test
    fun `alta normaliza y fuerza PENDIENTE sin fecha de hecho`() {
        every { repo.save(any()) } answers { firstArg() }

        val saved = service.create(
            v(nombre = "  ITV Golf  ", importe = "45.678").copy(estado = EstadoVencimiento.HECHO, fechaHecho = LocalDate.parse("2027-01-01")),
            userId = 3
        )

        assertEquals("ITV Golf", saved.nombre)
        assertEquals(BigDecimal("45.68"), saved.importe)
        assertEquals(3L, saved.userId)
        assertEquals(EstadoVencimiento.PENDIENTE, saved.estado)
        assertNull(saved.fechaHecho)
    }

    @Test
    fun `datos fuera de rango dan IllegalArgumentException y no llegan a la BD`() {
        listOf(
            v(nombre = "   "),
            v(nombre = "x".repeat(101)),
            v(diasAviso = -1),
            v(diasAviso = 366),
            v(importe = "-1"),
            v(importe = "1000000"),
            v(cadaMeses = 0),
            v(cadaMeses = 1201),
            v(fecha = "1999-12-31"),
            v(fecha = "2101-01-01"),
            v().copy(fechaBase = LocalDate.parse("1999-01-01")),
            v().copy(nota = "n".repeat(501))
        ).forEach { malo ->
            assertThrows(IllegalArgumentException::class.java, { service.create(malo, 1) }, malo.toString())
        }
        verify(exactly = 0) { repo.save(any()) }
    }

    @Test
    fun `gasto enlazado de otro usuario da 400 y el propio se acepta`() {
        every { subs.findByIdAndUserId(5, 1) } returns null
        every { subs.findByIdAndUserId(5, 2) } returns gasto(2)
        every { repo.save(any()) } answers { firstArg() }

        assertThrows(IllegalArgumentException::class.java) { service.create(v(subscriptionId = 5), 1) }
        assertEquals(5L, service.create(v(subscriptionId = 5), 2).subscriptionId)
    }

    @Test
    fun `marcar hecho cierra el actual y crea el siguiente con su fecha`() {
        val actual = v().copy(id = 7, userId = 1)
        every { repo.findForUpdateByIdAndUserId(7, 1) } returns actual
        every { repo.save(any()) } answers { firstArg() }

        val (cerrado, siguiente) = service.marcarHecho(7, 1, LocalDate.parse("2027-03-01"), v(fecha = "2029-03-10"))

        assertEquals(EstadoVencimiento.HECHO, cerrado.estado)
        assertEquals(LocalDate.parse("2027-03-01"), cerrado.fechaHecho)
        assertEquals(7L, cerrado.id)
        assertNotNull(siguiente)
        assertEquals(LocalDate.parse("2029-03-10"), siguiente!!.fecha)
        assertEquals(EstadoVencimiento.PENDIENTE, siguiente.estado)
        assertEquals(0L, siguiente.id)
        assertEquals(1L, siguiente.userId)
    }

    @Test
    fun `marcar hecho sin siguiente solo cierra`() {
        every { repo.findForUpdateByIdAndUserId(7, 1) } returns v().copy(id = 7, userId = 1)
        every { repo.save(any()) } answers { firstArg() }

        val (_, siguiente) = service.marcarHecho(7, 1, LocalDate.parse("2027-03-01"), null)

        assertNull(siguiente)
        verify(exactly = 1) { repo.save(any()) }
    }

    @Test
    fun `marcar hecho dos veces da IllegalStateException`() {
        every { repo.findForUpdateByIdAndUserId(7, 1) } returns
            v().copy(id = 7, userId = 1, estado = EstadoVencimiento.HECHO, fechaHecho = LocalDate.parse("2027-03-01"))

        assertThrows(IllegalStateException::class.java) {
            service.marcarHecho(7, 1, LocalDate.parse("2027-03-02"), v(fecha = "2029-03-10"))
        }
        verify(exactly = 0) { repo.save(any()) }
    }

    @Test
    fun `no se puede leer, editar, borrar ni marcar el de otro usuario`() {
        every { repo.findByIdAndUserId(7, 2) } returns null
        every { repo.findForUpdateByIdAndUserId(7, 2) } returns null

        assertThrows(NoSuchElementException::class.java) { service.findById(7, 2) }
        assertThrows(NoSuchElementException::class.java) { service.update(7, v(), 2) }
        assertThrows(NoSuchElementException::class.java) { service.delete(7, 2) }
        assertThrows(NoSuchElementException::class.java) { service.marcarHecho(7, 2, LocalDate.parse("2027-03-01"), null) }
        verify(exactly = 0) { repo.delete(any()) }
        verify(exactly = 0) { repo.save(any()) }
    }

    @Test
    fun `editar conserva estado y fecha de hecho guardados`() {
        val hecho = LocalDate.parse("2027-03-01")
        every { repo.findByIdAndUserId(7, 1) } returns
            v().copy(id = 7, userId = 1, estado = EstadoVencimiento.HECHO, fechaHecho = hecho)
        every { repo.save(any()) } answers { firstArg() }

        val saved = service.update(7, v(nombre = "ITV Polo"), 1)

        assertEquals("ITV Polo", saved.nombre)
        assertEquals(EstadoVencimiento.HECHO, saved.estado)
        assertEquals(hecho, saved.fechaHecho)
    }
}
