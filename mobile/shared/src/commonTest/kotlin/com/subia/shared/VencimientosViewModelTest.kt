package com.subia.shared

import com.russhwolf.settings.MapSettings
import com.subia.shared.cache.CacheRepository
import com.subia.shared.model.AuthTokens
import com.subia.shared.model.PlantillasVencimiento
import com.subia.shared.model.VencimientoRequest
import com.subia.shared.network.ApiClient
import com.subia.shared.repository.CategoryRepository
import com.subia.shared.repository.SubscriptionRepository
import com.subia.shared.repository.VencimientoRepository
import com.subia.shared.storage.TokenStorageProvider
import com.subia.shared.viewmodel.CLAVE_CACHE_VENCIMIENTOS
import com.subia.shared.viewmodel.OperacionVencimiento
import com.subia.shared.viewmodel.VencimientosUiState
import com.subia.shared.viewmodel.VencimientosViewModel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.content.TextContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** [VencimientosViewModel] contra un servidor simulado: lo que se envía al marcar hecho y al crear un seguro. */
class VencimientosViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val itvJson =
        """{"id":4,"tipo":"ITV_COCHE","nombre":"ITV","fecha":"2027-12-17","fechaBase":"2023-12-17","diasAviso":30,"estado":"PENDIENTE"}"""

    @Test
    fun marcarHecho_enviaElSiguienteDeLaSerie() = runTest {
        val (vm, cuerpos, cache) = vmCon(
            "GET /api/vencimientos" to """[$itvJson]""",
            "POST /api/vencimientos/4/hecho" to
                """{"cerrado":${itvJson.replace("PENDIENTE", "HECHO")},"siguiente":${itvJson.replace("\"id\":4", "\"id\":5").replace("2027-12-17", "2029-12-17")}}"""
        )
        val itv = (vm.uiState.first { it is VencimientosUiState.Success } as VencimientosUiState.Success).pendientes.single()

        vm.marcarHecho(itv, LocalDate(2027, 11, 2))
        assertEquals(OperacionVencimiento.Hecha(), vm.operacion.first { it !is OperacionVencimiento.EnCurso })

        val cuerpo = cuerpos.getValue("POST /api/vencimientos/4/hecho")
        assertTrue("\"fechaHecho\":\"2027-11-02\"" in cuerpo, cuerpo)
        assertTrue("\"fecha\":\"2029-12-17\"" in cuerpo, cuerpo)
        assertTrue("\"fechaBase\":\"2023-12-17\"" in cuerpo, cuerpo)
        // La lista solo muestra el nuevo pendiente; la caché guarda los dos.
        val lista = (vm.uiState.value as VencimientosUiState.Success).pendientes
        assertEquals(listOf(5L), lista.map { it.id })
        assertTrue("\"HECHO\"" in cache.getString(CLAVE_CACHE_VENCIMIENTOS).orEmpty())
    }

    @Test
    fun crearSeguroConImporte_creaElGastoAnualYEnviaSuId() = runTest {
        val (vm, cuerpos, _) = vmCon(
            "GET /api/vencimientos" to "[]",
            "GET /api/categories" to """[{"id":9,"name":"Seguros"},{"id":3,"name":"Transporte"}]""",
            "POST /api/subscriptions" to
                """{"id":55,"name":"Seguro del coche","price":300.0,"billingCycle":"YEARLY","renewalDate":"2027-03-01"}""",
            "POST /api/vencimientos" to
                """{"id":7,"tipo":"SEGURO","nombre":"Seguro del coche","fecha":"2027-03-01","diasAviso":30,"importe":300.0,"cadaMeses":12,"subscriptionId":55}"""
        )
        vm.uiState.first { it is VencimientosUiState.Success }
        val request = VencimientoRequest(
            tipo = "SEGURO", nombre = "Seguro del coche", fecha = "2027-03-01", fechaBase = null,
            diasAviso = 30, importe = 300.0, nota = null, cadaMeses = 12, subscriptionId = null
        )

        vm.crear(PlantillasVencimiento.porId("SEGURO_COCHE")!!, request)
        assertEquals(OperacionVencimiento.Hecha("ITV_COCHE"), vm.operacion.first { it !is OperacionVencimiento.EnCurso })

        val gasto = cuerpos.getValue("POST /api/subscriptions")
        listOf("\"price\":300.0", "\"billingCycle\":\"YEARLY\"", "\"intervaloMeses\":12", "\"categoryId\":9", "\"renewalDate\":\"2027-03-01\"")
            .forEach { assertTrue(it in gasto, gasto) }
        val venc = cuerpos.getValue("POST /api/vencimientos")
        assertTrue("\"subscriptionId\":55" in venc, venc)
        // Sin defaults: los null viajan también (el PUT reemplaza todos los campos).
        assertTrue("\"nota\":null" in venc, venc)
        assertEquals(listOf(7L), (vm.uiState.value as VencimientosUiState.Success).pendientes.map { it.id })
    }

    // ── Fixtures ─────────────────────────────────────────────────────────────

    /** VM con un servidor que responde `{"data": ...}` por "MÉTODO ruta" y guarda el último cuerpo de cada una. */
    private fun vmCon(vararg rutas: Pair<String, String>): Triple<VencimientosViewModel, Map<String, String>, CacheRepository> {
        val respuestas = rutas.toMap()
        val cuerpos = mutableMapOf<String, String>()
        val engine = MockEngine { request ->
            val clave = "${request.method.value} ${request.url.encodedPath}"
            when (val body = request.body) {
                is TextContent -> cuerpos[clave] = body.text
                is ByteArrayContent -> cuerpos[clave] = body.bytes().decodeToString()
                else -> {}
            }
            val datos = respuestas[clave] ?: error("Ruta no esperada: $clave")
            respond(
                """{"data":$datos}""",
                if (request.method == HttpMethod.Post) HttpStatusCode.Created else HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val api = ApiClient(baseUrl = "http://localhost", tokenStorage = Tokens, isDebug = false, httpEngine = engine)
        val cache = CacheRepository(MapSettings())
        val vm = VencimientosViewModel(VencimientoRepository(api), SubscriptionRepository(api), CategoryRepository(api), cache)
        return Triple(vm, cuerpos, cache)
    }

    private object Tokens : TokenStorageProvider {
        private val tokens = AuthTokens(accessToken = "a", refreshToken = "r")
        override fun saveTokens(tokens: AuthTokens) {}
        override fun getTokens(): AuthTokens = tokens
        override fun clearTokens() {}
        override fun hasTokens(): Boolean = true
    }
}
