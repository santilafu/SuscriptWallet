package com.subia.android.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.subia.android.MainActivity
import com.subia.android.R
import com.subia.android.ui.components.formatearImporte
import com.subia.android.ui.theme.BackgroundDark
import com.subia.android.ui.theme.Violet200
import com.subia.android.ui.theme.Violet400
import com.subia.android.ui.theme.Violet600
import com.subia.android.ui.theme.Violet800
import com.subia.android.ui.theme.Surface700
import com.subia.android.ui.theme.Surface800
import com.subia.android.ui.theme.Surface900
import com.subia.android.ui.theme.SurfaceLight
import com.subia.android.ui.theme.SurfaceVariantLight
import com.subia.android.ui.theme.TextPrimary
import com.subia.android.ui.theme.TextSecondary
import com.subia.android.ui.theme.Warning
import com.subia.android.ui.theme.WarningOnLight
import com.subia.shared.model.CobroPrevisto
import com.subia.shared.model.DashboardSummary
import com.subia.shared.model.Subscription
import com.subia.shared.model.calcularProyeccionCobros
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json

private val widgetJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

private const val PREFS = "subia_cache"
private const val KEY_SUMMARY = "dashboard_summary"
private const val KEY_SUBS = "dashboard_subscriptions"
private const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
private const val DIAS_WIDGET = 7

/** Cobros a 1 día o menos (hoy/mañana): se pintan en ámbar para que salten a la vista. */
private const val DIAS_URGENTE = 1

/**
 * Tamaños que reconoce el widget (SizeMode.Responsive): el launcher elige el mayor que quepa.
 * - COMPACTO (3×1): total del mes + próximo cobro, como siempre.
 * - MEDIANO (≈3×2): total + lista de los 3 próximos cobros.
 * - ALTO (≈3×3 o más): total + lista de hasta 6 cobros.
 */
private val TAM_COMPACTO = DpSize(180.dp, 80.dp)
private val TAM_MEDIANO = DpSize(180.dp, 150.dp)
private val TAM_ALTO = DpSize(180.dp, 230.dp)
private const val FILAS_MEDIANO = 3
private const val FILAS_ALTO = 6

/** Ámbar de aviso: oscuro sobre fondo claro y claro sobre fondo oscuro (mismos tokens que la app). */
private val ColorUrgente = ColorProvider(day = WarningOnLight, night = Warning)

/**
 * Lo que pinta el widget: total previsto del mes, cobros de los próximos 7 días ([proximos],
 * para la vista compacta) y todos los de la tira de 14 días ([lista], para la vista con lista).
 */
private data class DatosWidget(
    val totalMes: String?,
    val proximos: List<CobroPrevisto>,
    val lista: List<CobroPrevisto>,
    val hoy: LocalDate
)

/**
 * Widget de pantalla de inicio: total que viene este mes y el próximo cobro (más cuántos
 * quedan en la semana), calculados con la misma proyección que la tira del Dashboard a partir
 * de la caché de suscripciones ("subia_cache"). Colores del tema (claro/oscuro y Material You
 * si el usuario lo activó) vía [GlanceTheme] (W-01). Al pulsarlo abre la app en Inicio.
 */
class ResumenWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(TAM_COMPACTO, TAM_MEDIANO, TAM_ALTO))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Lectura de SharedPreferences + parseo JSON + proyección fuera del hilo principal.
        val datos = withContext(Dispatchers.IO) { leerDatos(context) }
        val dinamico = withContext(Dispatchers.IO) { materialYouActivado(context) }
        provideContent {
            // Material You si el usuario lo activó en Ajustes (Android 12+); si no, la paleta índigo de la app.
            val colores = if (dinamico && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) GlanceTheme.colors else ColoresMarca
            GlanceTheme(colors = colores) {
                ContenidoWidget(context, datos)
            }
        }
    }

    private fun leerDatos(context: Context): DatosWidget? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hoy = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

        val subs = prefs.getString(KEY_SUBS, null)
            ?.let { raw -> runCatching { widgetJson.decodeFromString<List<Subscription>>(raw) }.getOrNull() }
        if (subs != null) {
            val proyeccion = calcularProyeccionCobros(subs, hoy)
            val total = proyeccion.totalMesActual.entries.firstOrNull()
            return DatosWidget(
                totalMes = total?.let { formatearImporte(it.value, it.key) }
                    ?: formatearImporte(0.0, subs.firstOrNull()?.moneda ?: "EUR"),
                proximos = proyeccion.dias.take(DIAS_WIDGET).flatMap { it.cobros },
                lista = proyeccion.cobrosTira,
                hoy = hoy
            )
        }

        // Sin caché de suscripciones (instalación recién abierta): resumen del servidor si existe.
        val resumen = prefs.getString(KEY_SUMMARY, null)
            ?.let { raw -> runCatching { widgetJson.decodeFromString<DashboardSummary>(raw) }.getOrNull() }
            ?: return null
        return DatosWidget(
            totalMes = formatearImporte(resumen.gastoMensual, "EUR"),
            proximos = emptyList(),
            lista = emptyList(),
            hoy = hoy
        )
    }

    private fun materialYouActivado(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DYNAMIC_COLOR, false)
}

/** Misma paleta que `SubIATheme` (Theme.kt mantiene sus esquemas privados; se replican aquí los tokens usados). */
private val ColoresMarca = ColorProviders(
    light = lightColorScheme(
        primary = Violet600, onPrimary = SurfaceLight,
        primaryContainer = Violet200, onPrimaryContainer = Violet800,
        surface = SurfaceLight, onSurface = Surface900,
        surfaceVariant = SurfaceVariantLight, onSurfaceVariant = Surface700
    ),
    dark = darkColorScheme(
        primary = Violet400, onPrimary = BackgroundDark,
        primaryContainer = Violet800, onPrimaryContainer = Violet200,
        surface = Surface900, onSurface = TextPrimary,
        surfaceVariant = Surface800, onSurfaceVariant = TextSecondary
    )
)

@Composable
private fun ContenidoWidget(context: Context, datos: DatosWidget?) {
    val tam = LocalSize.current
    val colores = GlanceTheme.colors
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(colores.primaryContainer)
            .cornerRadius(16.dp)
            .padding(14.dp)
            .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
        verticalAlignment = if (tam.height < TAM_MEDIANO.height) Alignment.CenterVertically else Alignment.Top
    ) {
        when {
            tam.height < TAM_MEDIANO.height -> VistaCompacta(context, datos)
            tam.height < TAM_ALTO.height -> VistaLista(context, datos, FILAS_MEDIANO)
            else -> VistaLista(context, datos, FILAS_ALTO)
        }
    }
}

/**
 * Cabecera común: icono de la app + "Gasto este mes" + botón de actualizar, y debajo el importe.
 * El botón recalcula con la caché (al cambiar de día "Mañana" pasa a "Hoy" sin abrir la app).
 */
@Composable
private fun CabeceraTotal(context: Context, datos: DatosWidget?, tamTotal: Int) {
    val colores = GlanceTheme.colors
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(R.drawable.widget_logo),
            contentDescription = context.getString(R.string.app_name),
            modifier = GlanceModifier.size(18.dp).cornerRadius(5.dp)
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(
            text = context.getString(R.string.widget_monthly_label),
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = colores.onPrimaryContainer, fontSize = 12.sp),
            maxLines = 1
        )
        Image(
            provider = ImageProvider(R.drawable.ic_widget_refresh),
            contentDescription = context.getString(R.string.widget_refresh),
            colorFilter = ColorFilter.tint(colores.onPrimaryContainer),
            modifier = GlanceModifier
                .size(18.dp)
                .clickable(actionRunCallback<AccionRefrescarWidget>())
        )
    }
    Text(
        text = datos?.totalMes ?: "—",
        style = TextStyle(
            color = colores.onPrimaryContainer,
            fontSize = tamTotal.sp,
            fontWeight = FontWeight.Bold
        ),
        maxLines = 1
    )
}

/** 3×1: total del mes, próximo cobro (en ámbar si es hoy o mañana) y cuántos más esta semana. */
@Composable
private fun VistaCompacta(context: Context, datos: DatosWidget?) {
    val colores = GlanceTheme.colors
    CabeceraTotal(context, datos, tamTotal = 26)
    Spacer(GlanceModifier.height(4.dp))

    val proximo = datos?.proximos?.firstOrNull()
    val diasProximo = if (datos != null && proximo != null) datos.hoy.daysUntil(proximo.fecha) else null
    val linea = when {
        datos == null -> context.getString(R.string.widget_no_data)
        proximo == null || diasProximo == null -> context.getString(R.string.widget_no_charges_week)
        else -> context.getString(
            R.string.widget_next,
            "${proximo.nombre} · ${formatearImporte(proximo.importe, proximo.moneda)}",
            textoDiasRelativo(context, diasProximo)
        )
    }
    val urgente = diasProximo != null && diasProximo <= DIAS_URGENTE
    Text(
        text = linea,
        style = TextStyle(
            color = if (urgente) ColorUrgente else colores.onPrimaryContainer,
            fontSize = 12.sp,
            fontWeight = if (urgente) FontWeight.Bold else FontWeight.Medium
        ),
        maxLines = 1
    )
    val restantes = (datos?.proximos?.size ?: 0) - 1
    if (restantes > 0) {
        Text(
            text = context.resources.getQuantityString(R.plurals.widget_more_this_week, restantes, restantes),
            style = TextStyle(color = colores.onPrimaryContainer, fontSize = 11.sp),
            maxLines = 1
        )
    }
}

/** Widget grande: total del mes y lista de los próximos cobros (14 días), hasta [filas] filas. */
@Composable
private fun VistaLista(context: Context, datos: DatosWidget?, filas: Int) {
    val colores = GlanceTheme.colors
    CabeceraTotal(context, datos, tamTotal = 22)
    Spacer(GlanceModifier.height(8.dp))
    Text(
        text = context.getString(R.string.widget_upcoming_title),
        style = TextStyle(color = colores.onPrimaryContainer, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    )
    Spacer(GlanceModifier.height(2.dp))

    if (datos == null) {
        TextoSecundario(context.getString(R.string.widget_no_data))
        return
    }
    val lista = datos.lista
    when {
        lista.isEmpty() -> TextoSecundario(context.getString(R.string.widget_no_charges_upcoming))
        else -> {
            // Glance admite como mucho 10 hijos por Column: las filas van en su propia columna.
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                lista.take(filas).forEach { FilaCobro(context, it, datos.hoy) }
            }
            val restantes = lista.size - filas
            if (restantes > 0) {
                TextoSecundario(
                    context.resources.getQuantityString(R.plurals.widget_more_upcoming, restantes, restantes)
                )
            }
        }
    }
}

/** Una fila de la lista: nombre · importe · "Mañana" (ámbar y en negrita si es hoy o mañana). */
@Composable
private fun FilaCobro(context: Context, cobro: CobroPrevisto, hoy: LocalDate) {
    val colores = GlanceTheme.colors
    val dias = hoy.daysUntil(cobro.fecha)
    val urgente = dias <= DIAS_URGENTE
    val colorFecha = if (urgente) ColorUrgente else colores.onPrimaryContainer
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clickable(actionStartActivity(intentAbrirSuscripcion(context, cobro.suscripcionId))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = cobro.nombre,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = colores.onPrimaryContainer, fontSize = 12.sp),
            maxLines = 1
        )
        Text(
            text = formatearImporte(cobro.importe, cobro.moneda),
            modifier = GlanceModifier.padding(start = 8.dp),
            style = TextStyle(color = colores.onPrimaryContainer, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Text(
            text = textoDiasRelativo(context, dias),
            modifier = GlanceModifier.padding(start = 8.dp),
            style = TextStyle(
                color = colorFecha,
                fontSize = 11.sp,
                fontWeight = if (urgente) FontWeight.Bold else FontWeight.Normal
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun TextoSecundario(texto: String) {
    Text(
        text = texto,
        style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 11.sp),
        maxLines = 1
    )
}

/**
 * Abre la app en el detalle de la suscripción: mismo extra que los avisos de cobro
 * ([MainActivity.EXTRA_SUSCRIPCION_ID]). La URI propia hace único cada intent: los extras no
 * cuentan para distinguir PendingIntents y, sin ella, todas las filas abrirían la misma.
 */
private fun intentAbrirSuscripcion(context: Context, suscripcionId: Long): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        data = Uri.parse("subia://widget/suscripcion/$suscripcionId")
        if (suscripcionId > 0) putExtra(MainActivity.EXTRA_SUSCRIPCION_ID, suscripcionId)
    }

/** "Hoy", "Mañana", "En 3 días" fuera de Compose (recursos del contexto). */
private fun textoDiasRelativo(context: Context, dias: Int): String = when {
    dias <= 0 -> context.getString(R.string.day_today)
    dias == 1 -> context.getString(R.string.day_tomorrow)
    else -> context.resources.getQuantityString(R.plurals.in_n_days, dias, dias)
}

/** Repinta todas las instancias del widget (se llama cuando el Dashboard recibe datos frescos). */
suspend fun actualizarWidgetResumen(context: Context) {
    runCatching { ResumenWidget().updateAll(context.applicationContext) }
}

/** Botón "Actualizar" del widget: vuelve a leer la caché y repinta esa instancia. */
class AccionRefrescarWidget : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        ResumenWidget().update(context, glanceId)
    }
}

/** Receiver que registra el widget en el sistema. */
class ResumenWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ResumenWidget()
}
