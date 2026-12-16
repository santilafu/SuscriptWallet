package com.subia.android.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.subia.android.ui.getLogoDomain
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** Lado del logo en píxeles: nítido a 28 dp en pantallas xxxhdpi y ligero para RemoteViews. */
private const val LADO_PX = 112
/** Margen blanco alrededor del logo, como el fondo blanco de ServiceLogo en la app. */
private const val MARGEN_PX = 14
private const val RADIO_PX = 30f
/** Tiempo máximo por logo: el widget no se queda esperando a la red. */
private const val TIEMPO_POR_LOGO_MS = 4_000L

/**
 * Logos reales de los servicios para el widget, con las MISMAS URLs que ServiceLogo
 * (icon.horse y, si falla, el favicon de Google) y el cargador de imágenes de la app (Coil):
 * lo que ya se vio en la app sale de la caché en disco al instante y sin red. Cada logo se
 * pinta centrado sobre una tarjeta blanca redondeada, en un bitmap de software (RemoteViews
 * no admite bitmaps de hardware). Los servicios sin dominio conocido o sin logo se quedan sin
 * entrada en el mapa y el widget pinta su inicial.
 */
internal suspend fun cargarLogosWidget(context: Context, nombres: Collection<String>): Map<String, Bitmap> =
    coroutineScope {
        nombres.distinct().map { nombre ->
            async { nombre to cargarLogo(context, nombre) }
        }.awaitAll()
            .mapNotNull { (nombre, logo) -> logo?.let { nombre to it } }
            .toMap()
    }

private suspend fun cargarLogo(context: Context, nombre: String): Bitmap? {
    val dominio = getLogoDomain(nombre).takeIf { it.isNotEmpty() } ?: return null
    val urls = listOf(
        "https://icon.horse/icon/$dominio",
        "https://www.google.com/s2/favicons?domain=$dominio&sz=128"
    )
    for (url in urls) {
        val bitmap = withTimeoutOrNull(TIEMPO_POR_LOGO_MS) {
            val peticion = ImageRequest.Builder(context)
                .data(url)
                .size(LADO_PX - 2 * MARGEN_PX)
                .allowHardware(false)
                .build()
            (context.imageLoader.execute(peticion) as? SuccessResult)?.drawable
                ?.toBitmap(LADO_PX - 2 * MARGEN_PX, LADO_PX - 2 * MARGEN_PX, Bitmap.Config.ARGB_8888)
        }
        if (bitmap != null) return sobreTarjetaBlanca(bitmap)
    }
    return null
}

/** El logo centrado sobre un cuadrado blanco de esquinas redondeadas (igual en todas las versiones). */
private fun sobreTarjetaBlanca(logo: Bitmap): Bitmap {
    val salida = Bitmap.createBitmap(LADO_PX, LADO_PX, Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(salida)
    val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    lienzo.drawRoundRect(RectF(0f, 0f, LADO_PX.toFloat(), LADO_PX.toFloat()), RADIO_PX, RADIO_PX, pintura)
    lienzo.drawBitmap(logo, MARGEN_PX.toFloat(), MARGEN_PX.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
    return salida
}
