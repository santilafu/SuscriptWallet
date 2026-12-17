package com.subia.integration

import com.fasterxml.jackson.databind.ObjectMapper
import com.subia.model.BillingCycle
import com.subia.model.Category
import com.subia.model.EstadoVencimiento
import com.subia.model.Subscription
import com.subia.model.User
import com.subia.repository.CategoryRepository
import com.subia.repository.SubscriptionRepository
import com.subia.repository.UserRepository
import com.subia.repository.VencimientoRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIf
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** API de vencimientos (V19) de punta a punta contra PostgreSQL real. */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("com.subia.integration.TestDatabase#available")
class VencimientoIntegrationTest {

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun props(registry: DynamicPropertyRegistry) = TestDatabase.register(registry)

        private val ipCounter = AtomicInteger(1)
    }

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var userRepository: UserRepository
    @Autowired lateinit var categoryRepository: CategoryRepository
    @Autowired lateinit var subscriptionRepository: SubscriptionRepository
    @Autowired lateinit var vencimientoRepository: VencimientoRepository
    @Autowired lateinit var objectMapper: ObjectMapper

    /** IP distinta por petición para no tropezar con el rate limit por IP. */
    private fun ip() = "10.71.${ipCounter.get() / 250}.${ipCounter.getAndIncrement() % 250 + 1}"

    private fun newUser(): User = userRepository.save(
        User(email = "venc-${UUID.randomUUID().toString().take(8)}@example.com", passwordHash = "x", emailVerified = true)
    )

    private fun gasto(user: User): Subscription {
        val cat = categoryRepository.save(Category(name = "Seguros-${UUID.randomUUID().toString().take(6)}", color = "#0ea5e9", icon = "🛡"))
        return subscriptionRepository.save(
            Subscription(
                name = "Seguro coche", price = BigDecimal("300.00"), billingCycle = BillingCycle.YEARLY, intervaloMeses = 12,
                renewalDate = LocalDate.now().plusDays(40), category = cat, userId = user.id
            )
        )
    }

    private fun body(
        nombre: String = "ITV Golf", fecha: String = "2027-03-10", tipo: String = "ITV_COCHE",
        subscriptionId: Long? = null, importe: Any? = null
    ) = mapOf(
        "tipo" to tipo, "nombre" to nombre, "fecha" to fecha, "fechaBase" to "2023-03-10",
        "diasAviso" to 30, "importe" to importe, "nota" to null, "cadaMeses" to null,
        "subscriptionId" to subscriptionId
    )

    private fun call(method: String, url: String, user: User, json: Any? = null): ResultActionsDsl {
        val dsl: org.springframework.test.web.servlet.MockHttpServletRequestDsl.() -> Unit = {
            with(jwt().jwt { it.subject(user.email) })
            header("X-Forwarded-For", ip())
            if (json != null) {
                contentType = MediaType.APPLICATION_JSON
                content = if (json is String) json else objectMapper.writeValueAsString(json)
            }
        }
        return when (method) {
            "GET" -> mockMvc.get(url, dsl = dsl)
            "POST" -> mockMvc.post(url, dsl = dsl)
            "PUT" -> mockMvc.put(url, dsl = dsl)
            else -> mockMvc.delete(url, dsl = dsl)
        }
    }

    private fun crear(user: User, json: Any = body()): Long {
        val res = call("POST", "/api/vencimientos", user, json).andExpect { status { isCreated() } }.andReturn()
        return objectMapper.readTree(res.response.contentAsString)["data"]["id"].asLong()
    }

    @Test
    fun `CRUD completo con el JSON del contrato`() {
        val owner = newUser()
        call("POST", "/api/vencimientos", owner, body(nombre = "  DNI  ", tipo = "DNI", fecha = "2030-05-01", importe = 12)).andExpect {
            status { isCreated() }
            jsonPath("$.data.nombre") { value("DNI") }
            jsonPath("$.data.tipo") { value("DNI") }
            jsonPath("$.data.fecha") { value("2030-05-01") }
            jsonPath("$.data.fechaBase") { value("2023-03-10") }
            jsonPath("$.data.diasAviso") { value(30) }
            jsonPath("$.data.importe") { value(12.0) }
            jsonPath("$.data.estado") { value("PENDIENTE") }
            jsonPath("$.data.fechaHecho") { value(null) }
            jsonPath("$.data.subscriptionId") { value(null) }
        }
        val itv = crear(owner)

        // Orden por fecha ascendente: la ITV (2027) antes que el DNI (2030)
        call("GET", "/api/vencimientos", owner).andExpect {
            status { isOk() }
            jsonPath("$.data.length()") { value(2) }
            jsonPath("$.data[0].id") { value(itv) }
            jsonPath("$.data[1].nombre") { value("DNI") }
        }

        call("PUT", "/api/vencimientos/$itv", owner, body(nombre = "ITV Polo", fecha = "2027-04-01")).andExpect {
            status { isOk() }
            jsonPath("$.data.nombre") { value("ITV Polo") }
            jsonPath("$.data.fecha") { value("2027-04-01") }
        }
        assertEquals("ITV Polo", vencimientoRepository.findById(itv).orElseThrow().nombre)

        call("DELETE", "/api/vencimientos/$itv", owner).andExpect { status { isNoContent() } }
        assertEquals(1, vencimientoRepository.findByUserIdOrderByFechaAscIdAsc(owner.id).size)
    }

    @Test
    fun `hecho cierra el actual, crea el siguiente y la segunda vez da 409`() {
        val owner = newUser()
        val id = crear(owner)
        val hecho = mapOf("fechaHecho" to "2027-03-01", "siguiente" to body(fecha = "2029-03-10"))

        call("POST", "/api/vencimientos/$id/hecho", owner, hecho).andExpect {
            status { isOk() }
            jsonPath("$.data.cerrado.id") { value(id) }
            jsonPath("$.data.cerrado.estado") { value("HECHO") }
            jsonPath("$.data.cerrado.fechaHecho") { value("2027-03-01") }
            jsonPath("$.data.siguiente.estado") { value("PENDIENTE") }
            jsonPath("$.data.siguiente.fecha") { value("2029-03-10") }
        }
        assertEquals(2, vencimientoRepository.findByUserIdOrderByFechaAscIdAsc(owner.id).size)

        call("POST", "/api/vencimientos/$id/hecho", owner, hecho).andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("CONFLICT") }
        }
        assertEquals(2, vencimientoRepository.findByUserIdOrderByFechaAscIdAsc(owner.id).size)
    }

    @Test
    fun `hecho sin siguiente responde siguiente null`() {
        val owner = newUser()
        val id = crear(owner, body(tipo = "GARANTIA"))
        call("POST", "/api/vencimientos/$id/hecho", owner, mapOf("fechaHecho" to "2027-03-01", "siguiente" to null)).andExpect {
            status { isOk() }
            jsonPath("$.data.cerrado.estado") { value("HECHO") }
            jsonPath("$.data.siguiente") { value(null) }
        }
    }

    @Test
    fun `hecho con un siguiente no valido da 400 y no cierra nada`() {
        val owner = newUser()
        val id = crear(owner)
        call("POST", "/api/vencimientos/$id/hecho", owner, mapOf("fechaHecho" to "2027-03-01", "siguiente" to body(fecha = "2200-01-01")))
            .andExpect { status { isBadRequest() } }
        val guardado = vencimientoRepository.findById(id).orElseThrow()
        assertEquals(EstadoVencimiento.PENDIENTE, guardado.estado)
        assertNull(guardado.fechaHecho)
        assertEquals(1, vencimientoRepository.findByUserIdOrderByFechaAscIdAsc(owner.id).size)
    }

    @Test
    fun `el vencimiento de otro usuario da 404`() {
        val owner = newUser(); val intruso = newUser()
        val id = crear(owner)
        call("PUT", "/api/vencimientos/$id", intruso, body(nombre = "Hackeado")).andExpect { status { isNotFound() } }
        call("DELETE", "/api/vencimientos/$id", intruso).andExpect { status { isNotFound() } }
        call("POST", "/api/vencimientos/$id/hecho", intruso, mapOf("fechaHecho" to "2027-03-01")).andExpect { status { isNotFound() } }
        call("GET", "/api/vencimientos", intruso).andExpect { jsonPath("$.data.length()") { value(0) } }
        val guardado = vencimientoRepository.findById(id).orElseThrow()
        assertEquals("ITV Golf", guardado.nombre)
        assertEquals(EstadoVencimiento.PENDIENTE, guardado.estado)
    }

    @Test
    fun `fecha con formato malo, tipo desconocido o gasto ajeno dan 400`() {
        val owner = newUser(); val otro = newUser()
        call("POST", "/api/vencimientos", owner, body(fecha = "10/03/2027")).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("VALIDATION_ERROR") }
        }
        call("POST", "/api/vencimientos", owner, body(tipo = "PASAPORTE")).andExpect { status { isBadRequest() } }
        call("POST", "/api/vencimientos", owner, body(subscriptionId = gasto(otro).id)).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("VALIDATION_ERROR") }
        }
        val id = crear(owner)
        call("POST", "/api/vencimientos/$id/hecho", owner, mapOf("fechaHecho" to "2027-13-01")).andExpect { status { isBadRequest() } }
        assertEquals(1, vencimientoRepository.findByUserIdOrderByFechaAscIdAsc(owner.id).size)
    }

    @Test
    fun `borrar el gasto enlazado deja subscriptionId a null`() {
        val owner = newUser()
        val sub = gasto(owner)
        val id = crear(owner, body(tipo = "SEGURO", nombre = "Seguro coche", subscriptionId = sub.id))
        assertEquals(sub.id, vencimientoRepository.findById(id).orElseThrow().subscriptionId)

        call("DELETE", "/api/subscriptions/${sub.id}", owner).andExpect { status { isNoContent() } }

        assertNull(vencimientoRepository.findById(id).orElseThrow().subscriptionId)
        call("GET", "/api/vencimientos", owner).andExpect { jsonPath("$.data[0].subscriptionId") { value(null) } }
    }
}
