package com.subia.shared

import com.subia.shared.model.EstadoVencimiento
import com.subia.shared.model.ESTADO_HECHO
import com.subia.shared.model.PlantillasVencimiento
import com.subia.shared.model.TipoAvisoVencimiento
import com.subia.shared.model.TipoVencimiento
import com.subia.shared.model.Vencimiento
import com.subia.shared.model.avisosVencimientos
import com.subia.shared.model.diasHasta
import com.subia.shared.model.estadoVisible
import com.subia.shared.model.fechaGarantia
import com.subia.shared.model.primeroDelMes
import com.subia.shared.model.proximaItv
import com.subia.shared.model.purgarAvisosAntiguos
import com.subia.shared.model.siguienteFecha
import com.subia.shared.model.sugerenciaTras
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Reglas de fechas y avisos de los vencimientos (funciones puras, fechas fijas). */
class ReglasVencimientoTest {

    private val hoy = LocalDate(2026, 12, 17)
    private fun d(iso: String) = LocalDate.parse(iso)

    private fun v(
        tipo: String,
        fecha: String,
        fechaBase: String? = null,
        cadaMeses: Int? = null,
        diasAviso: Int = 30,
        id: Long = 1
    ) = Vencimiento(id = id, tipo = tipo, nombre = "X", fecha = fecha, fechaBase = fechaBase, diasAviso = diasAviso, cadaMeses = cadaMeses)

    // ── ITV ──────────────────────────────────────────────────────────────────

    @Test
    fun itvCoche_segunLosAniosDesdeLaMatriculacion() {
        // hace 3 años → a los 4; 5 → 6; 9 → 10; 12 → 13 (desde los 10, cada año)
        assertEquals(d("2027-12-17"), proximaItv(TipoVencimiento.ITV_COCHE, d("2023-12-17"), hoy, false))
        assertEquals(d("2027-12-17"), proximaItv(TipoVencimiento.ITV_COCHE, d("2021-12-17"), hoy, false))
        assertEquals(d("2027-12-17"), proximaItv(TipoVencimiento.ITV_COCHE, d("2017-12-17"), hoy, false))
        assertEquals(d("2027-11-01"), proximaItv(TipoVencimiento.ITV_COCHE, d("2014-11-01"), hoy, false))
        // Justo hoy cuenta al crear.
        assertEquals(hoy, proximaItv(TipoVencimiento.ITV_COCHE, d("2022-12-17"), hoy, false))
    }

    @Test
    fun itvMoto_cadaDosAnios() {
        // 12 años: la serie es 4, 6, 8, 10, 12 → hoy; con 13 → a los 14.
        assertEquals(hoy, proximaItv(TipoVencimiento.ITV_MOTO, d("2014-12-17"), hoy, false))
        assertEquals(d("2027-12-17"), proximaItv(TipoVencimiento.ITV_MOTO, d("2013-12-17"), hoy, false))
    }

    @Test
    fun itv_marcarHechaAntesDeTiempo_vaALaSiguienteDeLaSerie() {
        // Tocaba a los 4 (2027-12-17) y se pasa en noviembre: la siguiente es a los 6.
        val itv = v(TipoVencimiento.ITV_COCHE, "2027-12-17", fechaBase = "2023-12-17")
        assertEquals(d("2029-12-17"), siguienteFecha(itv, d("2027-11-02")))
        // Pasada tarde: la primera de la serie después de la fecha del hecho.
        assertEquals(d("2029-12-17"), siguienteFecha(itv, d("2028-01-20")))
    }

    @Test
    fun itv_sinMatriculacion_cocheUnAnioMotoDos() {
        assertEquals(d("2027-11-02"), siguienteFecha(v(TipoVencimiento.ITV_COCHE, "2026-11-30"), d("2026-11-02")))
        assertEquals(d("2028-11-02"), siguienteFecha(v(TipoVencimiento.ITV_MOTO, "2026-11-30"), d("2026-11-02")))
    }

    // ── Resto de tipos ───────────────────────────────────────────────────────

    @Test
    fun garantia_tresAniosYSinSiguiente() {
        assertEquals(d("2028-03-15"), fechaGarantia(d("2025-03-15")))
        assertNull(siguienteFecha(v(TipoVencimiento.GARANTIA, "2028-03-15"), hoy))
    }

    @Test
    fun dniYCarne_noCalculan() {
        assertNull(siguienteFecha(v(TipoVencimiento.DNI, "2027-01-10"), hoy))
        assertNull(siguienteFecha(v(TipoVencimiento.CARNE, "2027-01-10"), hoy))
    }

    @Test
    fun seguroEImpuesto_fechaMasDoceMeses() {
        assertEquals(d("2027-12-01"), siguienteFecha(v(TipoVencimiento.SEGURO, "2026-12-01", cadaMeses = 12), hoy))
        assertEquals(d("2027-06-01"), siguienteFecha(v(TipoVencimiento.IMPUESTO, "2026-06-01", cadaMeses = 12), hoy))
    }

    @Test
    fun revision_desdeLaFechaDelHecho() {
        val caldera = v(TipoVencimiento.REVISION, "2026-12-01", fechaBase = "2024-12-01", cadaMeses = 24)
        assertEquals(d("2028-12-10"), siguienteFecha(caldera, d("2026-12-10")))
    }

    @Test
    fun otroMensual_avanzaHastaPasarLaFechaDelHecho() {
        val otro = v(TipoVencimiento.OTRO, "2026-10-15", cadaMeses = 1)
        assertEquals(d("2027-01-15"), siguienteFecha(otro, d("2026-12-20")))
        assertNull(siguienteFecha(v(TipoVencimiento.OTRO, "2026-10-15"), hoy))
        // Un tipo que la app no conoce se trata como "otro".
        assertEquals(d("2027-10-15"), siguienteFecha(v("NUEVO", "2026-10-15", cadaMeses = 12), hoy))
    }

    @Test
    fun treintaYUnoDeEnero_masUnMes_esFinDeFebrero() {
        assertEquals(d("2027-02-28"), siguienteFecha(v(TipoVencimiento.OTRO, "2027-01-31", cadaMeses = 1), d("2027-01-31")))
        assertEquals(d("2028-02-29"), siguienteFecha(v(TipoVencimiento.OTRO, "2028-01-31", cadaMeses = 1), d("2028-01-31")))
        // Desde el ancla: dos meses después vuelve al 31.
        assertEquals(d("2027-03-31"), siguienteFecha(v(TipoVencimiento.OTRO, "2027-01-31", cadaMeses = 1), d("2027-03-01")))
    }

    @Test
    fun primeroDelMes_estaVezOElAnioQueViene() {
        assertEquals(d("2027-06-01"), primeroDelMes(6, hoy))
        assertEquals(d("2027-12-01"), primeroDelMes(12, hoy))
        assertEquals(d("2026-12-01"), primeroDelMes(12, d("2026-12-01")))
    }

    // ── Estado visible ───────────────────────────────────────────────────────

    @Test
    fun estados() {
        assertEquals(EstadoVencimiento.VENCIDO, estadoVisible(v(TipoVencimiento.DNI, "2026-12-16"), hoy))
        assertEquals(EstadoVencimiento.PROXIMO, estadoVisible(v(TipoVencimiento.DNI, "2026-12-17"), hoy))
        assertEquals(EstadoVencimiento.PROXIMO, estadoVisible(v(TipoVencimiento.DNI, "2027-01-16", diasAviso = 30), hoy))
        assertEquals(EstadoVencimiento.AL_DIA, estadoVisible(v(TipoVencimiento.DNI, "2027-01-17", diasAviso = 30), hoy))
        assertEquals(EstadoVencimiento.AL_DIA, estadoVisible(v(TipoVencimiento.DNI, "mal"), hoy))
        assertEquals(-1, diasHasta(d("2026-12-16"), hoy))
        assertEquals(30, diasHasta(d("2027-01-16"), hoy))
    }

    // ── Avisos ───────────────────────────────────────────────────────────────

    @Test
    fun avisoPrevio_dentroDeLosDiasDeAviso() {
        val avisos = avisosVencimientos(listOf(v(TipoVencimiento.DNI, "2027-01-10", diasAviso = 30, id = 5)), hoy, emptySet())
        assertEquals(1, avisos.size)
        assertEquals(TipoAvisoVencimiento.PREVIO, avisos[0].tipo)
        assertEquals("VENC_PREVIO:5@2027-01-10", avisos[0].clave)
        assertEquals(24, avisos[0].dias)
        // Fuera de la ventana, nada.
        assertTrue(avisosVencimientos(listOf(v(TipoVencimiento.DNI, "2027-02-10", diasAviso = 30)), hoy, emptySet()).isEmpty())
    }

    @Test
    fun avisoDelDia_sinPrevioYRecuperaHastaSieteDias() {
        val hoyMismo = avisosVencimientos(listOf(v(TipoVencimiento.ITV_COCHE, "2026-12-17", id = 2)), hoy, emptySet())
        assertEquals(listOf("VENC_DIA:2@2026-12-17"), hoyMismo.map { it.clave })
        val tarde = avisosVencimientos(listOf(v(TipoVencimiento.ITV_COCHE, "2026-12-10", id = 2)), hoy, emptySet())
        assertEquals(TipoAvisoVencimiento.DIA, tarde.single().tipo)
        assertEquals(-7, tarde.single().dias)
        assertTrue(avisosVencimientos(listOf(v(TipoVencimiento.ITV_COCHE, "2026-12-09")), hoy, emptySet()).isEmpty())
    }

    @Test
    fun avisos_deduplicanYSoloPendientes() {
        val lista = listOf(
            v(TipoVencimiento.SEGURO, "2026-12-20", id = 1),
            v(TipoVencimiento.SEGURO, "2026-12-20", id = 2).copy(estado = ESTADO_HECHO),
            v(TipoVencimiento.OTRO, "2026-12-20", diasAviso = 0, id = 3)
        )
        val avisos = avisosVencimientos(lista, hoy, setOf("VENC_PREVIO:1@2026-12-20"))
        assertTrue(avisos.isEmpty(), "ya avisado, hecho o sin días de aviso: $avisos")
        // El del día es otra clave: sale aunque ya saliera el previo.
        assertEquals(1, avisosVencimientos(lista, d("2026-12-20"), setOf("VENC_PREVIO:1@2026-12-20")).count { it.vencimiento.id == 1L })
    }

    @Test
    fun purgar_conservaLosDeVencimientosDuranteLaRecuperacion() {
        val ya = setOf("VENC_DIA:1@2026-12-10", "VENC_DIA:2@2026-12-09", "COBRO:3@2026-12-16")
        assertEquals(setOf("VENC_DIA:1@2026-12-10"), purgarAvisosAntiguos(ya, hoy))
    }

    // ── Plantillas ───────────────────────────────────────────────────────────

    @Test
    fun plantillas_sugerenciasYGastos() {
        assertEquals("ITV_COCHE", sugerenciaTras("SEGURO_COCHE"))
        assertEquals("IMPUESTO_CIRCULACION", sugerenciaTras("ITV_MOTO"))
        assertEquals("CARNE", sugerenciaTras("DNI"))
        assertNull(sugerenciaTras("GARANTIA"))
        assertEquals(15, PlantillasVencimiento.todas.size)
        assertEquals("Hogar y suministros", PlantillasVencimiento.porId("IBI")?.categoriaGasto)
        assertEquals("OTRO", PlantillasVencimiento.deTipo("DESCONOCIDO").id)
    }
}
