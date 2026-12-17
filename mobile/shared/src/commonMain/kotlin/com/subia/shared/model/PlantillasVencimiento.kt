package com.subia.shared.model

/** Qué campos pide el formulario corto de cada plantilla. */
enum class FormularioVencimiento {
    /** Fecha de la próxima ITV o fecha de matriculación. */
    ITV,
    /** Fecha de caducidad (DNI, carné). */
    CADUCIDAD,
    /** Fecha de renovación + importe anual. */
    SEGURO,
    /** Mes de cobro + importe (IBI, impuesto de circulación). */
    MES_COBRO,
    /** Producto + fecha de compra; fin de garantía precalculado y editable. */
    GARANTIA,
    /** Última revisión + cada 1/2/5 años. */
    REVISION,
    /** Nombre, fecha y repetición libre. */
    OTRO
}

/**
 * Plantilla del catálogo de vencimientos. El texto visible lo pone cada plataforma por [id].
 *
 * @property categoriaGasto nombre de la categoría global del gasto anual que se crea al guardar
 *   con importe; null = no crea gasto.
 */
data class PlantillaVencimiento(
    val id: String,
    val tipo: String,
    val diasAviso: Int,
    val formulario: FormularioVencimiento,
    val cadaMeses: Int? = null,
    val categoriaGasto: String? = null
) {
    val creaGasto: Boolean get() = categoriaGasto != null
}

object PlantillasVencimiento {
    private const val SEGUROS = "Seguros"

    val todas: List<PlantillaVencimiento> = listOf(
        PlantillaVencimiento("ITV_COCHE", TipoVencimiento.ITV_COCHE, 30, FormularioVencimiento.ITV),
        PlantillaVencimiento("ITV_MOTO", TipoVencimiento.ITV_MOTO, 30, FormularioVencimiento.ITV),
        PlantillaVencimiento("DNI", TipoVencimiento.DNI, 60, FormularioVencimiento.CADUCIDAD),
        PlantillaVencimiento("CARNE", TipoVencimiento.CARNE, 60, FormularioVencimiento.CADUCIDAD),
        PlantillaVencimiento("SEGURO_COCHE", TipoVencimiento.SEGURO, 30, FormularioVencimiento.SEGURO, 12, SEGUROS),
        PlantillaVencimiento("SEGURO_MOTO", TipoVencimiento.SEGURO, 30, FormularioVencimiento.SEGURO, 12, SEGUROS),
        PlantillaVencimiento("SEGURO_CASA", TipoVencimiento.SEGURO, 30, FormularioVencimiento.SEGURO, 12, SEGUROS),
        PlantillaVencimiento("SEGURO_VIDA", TipoVencimiento.SEGURO, 30, FormularioVencimiento.SEGURO, 12, SEGUROS),
        PlantillaVencimiento("SEGURO_OTRO", TipoVencimiento.SEGURO, 30, FormularioVencimiento.SEGURO, 12, SEGUROS),
        PlantillaVencimiento("IBI", TipoVencimiento.IMPUESTO, 15, FormularioVencimiento.MES_COBRO, 12, "Hogar y suministros"),
        PlantillaVencimiento("IMPUESTO_CIRCULACION", TipoVencimiento.IMPUESTO, 15, FormularioVencimiento.MES_COBRO, 12, "Transporte"),
        PlantillaVencimiento("GARANTIA", TipoVencimiento.GARANTIA, 30, FormularioVencimiento.GARANTIA),
        PlantillaVencimiento("REVISION_CALDERA", TipoVencimiento.REVISION, 30, FormularioVencimiento.REVISION, 12),
        PlantillaVencimiento("REVISION_AIRE", TipoVencimiento.REVISION, 30, FormularioVencimiento.REVISION, 12),
        PlantillaVencimiento("OTRO", TipoVencimiento.OTRO, 7, FormularioVencimiento.OTRO)
    )

    fun porId(id: String?): PlantillaVencimiento? = todas.firstOrNull { it.id == id }

    /**
     * Plantilla con la que editar un vencimiento ya guardado (el servidor solo guarda el tipo):
     * la primera de su tipo; un tipo desconocido se edita como "otro".
     */
    fun deTipo(tipo: String): PlantillaVencimiento =
        todas.firstOrNull { it.tipo == tipo } ?: todas.last()
}

/**
 * Plantilla que se sugiere añadir después de crear [plantillaId] (nunca obligatoria): seguro del
 * coche → ITV del coche; ITV → impuesto de circulación; DNI → carné. null si no hay.
 */
fun sugerenciaTras(plantillaId: String): String? = when (plantillaId) {
    "SEGURO_COCHE" -> "ITV_COCHE"
    "ITV_COCHE", "ITV_MOTO" -> "IMPUESTO_CIRCULACION"
    "DNI" -> "CARNE"
    else -> null
}
