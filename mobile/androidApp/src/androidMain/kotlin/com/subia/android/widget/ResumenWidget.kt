package com.subia.android.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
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
/** Pestaña elegida en el widget: false = próximos 7 días, true = lo que queda del mes. */
private const val KEY_VISTA_MES = "widget_vista_mes"
private const val DIAS_SEMANA = 7

/** Cobros a 1 día o menos (hoy/mañana): etiqueta ámbar para que salten a la vista. */
private const val DIAS_URGENTE = 1

/**
 * Tamaños que reconoce el widget (SizeMode.Responsive): el launcher elige el mayor que quepa.
 * - COMPACTO (3×1): lo que queda por pagar este mes y el próximo cobro.
 * - MEDIANO (≈3×2): cabecera con acciones, total con barra del mes y 2 cobros.
 * - ALTO (≈3×3): además, pestañas "7 días / Este mes" y 3 cobros.
 * - MUY_ALTO (≈3×4 o más): pestañas y 4 cobros.
 */
private val TAM_COMPACTO = DpSize(180.dp, 80.dp)
private val TAM_MEDIANO = DpSize(180.dp, 150.dp)
private val TAM_ALTO = DpSize(180.dp, 230.dp)
private val TAM_MUY_ALTO = DpSize(180.dp, 300.dp)

/** Ámbar de aviso: texto oscuro sobre fondo claro y claro sobre oscuro (mismos tokens que la app). */
private val ColorUrgente = ColorProvider(day = WarningOnLight, night = Warning)
/** Fondo de la etiqueta "Hoy/Mañana": ámbar muy suave (amber-100 en claro, ámbar al 20 % en oscuro). */
private val ColorUrgenteFondo = ColorProvider(day = Color(0xFFFEF3C7), night = Color(0x33F59E0B))

/**
 * Lo que pinta el widget.
 * @property porPagar lo que queda por cobrar este mes (desde hoy), ya formateado.
 * @property totalMes lo que vence en el mes natural entero, o null si no se conoce.
 * @property progreso fracción ya pagada del mes (0..1), o null si no hay cobros este mes.
 * @property semana cobros de los próximos 7 días; [mes] los que quedan del mes natural.
 */
private data class DatosWidget(
    val porPagar: String,
    val totalMes: String?,
    val progreso: Float?,
    val semana: List<CobroPrevisto>,
    val mes: List<CobroPrevisto>,
    val hoy: LocalDate,
    /** Logo real de cada servicio por nombre (ver [cargarLogosWidget]); sin entrada → inicial. */
    val logos: Map<String, Bitmap> = emptyMap()
)

/** Cobros como mucho visibles a la vez (4 filas en cada pestaña): solo de esos se cargan logos. */
private const val MAX_FILAS = 4

/**
 * Widget de pantalla de inicio. Diseño limpio sobre la superficie del tema (blanco / gris muy
 * oscuro) con el violeta de la marca como acento; con Material You activado en Ajustes toma los
 * colores del fondo de pantalla (Android 12+).
 *
 * Interacción sin abrir la app: pestañas "7 días / Este mes" y botón de actualizar. Abre la app
 * en el sitio justo: "+" → nueva suscripción, cada cobro → su ficha, el resto → Inicio.
 * Los datos salen de la caché de suscripciones ("subia_cache"), con la misma proyección que el
 * Dashboard: el widget nunca llama al servidor.
 */
class ResumenWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(TAM_COMPACTO, TAM_MEDIANO, TAM_ALTO, TAM_MUY_ALTO))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Lectura de SharedPreferences + parseo JSON + proyección fuera del hilo principal.
        val datos = withContext(Dispatchers.IO) { leerDatos(context) }?.let { d ->
            // Logos de los cobros que pueden verse (caché de Coil; la red solo si falta alguno).
            val nombres = (d.semana.take(MAX_FILAS) + d.mes.take(MAX_FILAS)).map { it.nombre }
            d.copy(logos = runCatching { cargarLogosWidget(context, nombres) }.getOrDefault(emptyMap()))
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dinamico = withContext(Dispatchers.IO) { prefs.getBoolean(KEY_DYNAMIC_COLOR, false) }
        val vistaMes = withContext(Dispatchers.IO) { prefs.getBoolean(KEY_VISTA_MES, false) }
        provideContent {
            // Material You si el usuario lo activó en Ajustes (Android 12+); si no, la paleta de la app.
            val colores = if (dinamico && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) GlanceTheme.colors else ColoresMarca
            GlanceTheme(colors = colores) {
                ContenidoWidget(context, datos, vistaMes)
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
            // Una sola divisa en pantalla: la de lo que queda por pagar (o la del mes, o la primera).
            val moneda = proyeccion.totalMesActual.keys.firstOrNull()
                ?: proyeccion.totalMesCompleto.keys.firstOrNull()
                ?: subs.firstOrNull()?.moneda ?: "EUR"
            val restante = proyeccion.totalMesActual[moneda] ?: 0.0
            val completo = proyeccion.totalMesCompleto[moneda]
            val progreso = completo?.takeIf { it > 0.0 }
                ?.let { ((it - restante) / it).toFloat().coerceIn(0f, 1f) }
            return DatosWidget(
                porPagar = formatearImporte(restante, moneda),
                totalMes = completo?.takeIf { it > 0.0 }?.let { formatearImporte(it, moneda) },
                progreso = progreso,
                semana = proyeccion.dias.take(DIAS_SEMANA).flatMap { it.cobros },
                mes = proyeccion.diasMes.filter { it.fecha >= hoy }.flatMap { it.cobros },
                hoy = hoy
            )
        }

        // Sin caché de suscripciones (instalación recién abierta): resumen del servidor si existe.
        val resumen = prefs.getString(KEY_SUMMARY, null)
            ?.let { raw -> runCatching { widgetJson.decodeFromString<DashboardSummary>(raw) }.getOrNull() }
            ?: return null
        return DatosWidget(
            porPagar = formatearImporte(resumen.gastoMensual, "EUR"),
            totalMes = null,
            progreso = null,
            semana = emptyList(),
            mes = emptyList(),
            hoy = hoy
        )
    }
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

// ───────────────────────────── Interfaz ─────────────────────────────

@Composable
private fun ContenidoWidget(context: Context, datos: DatosWidget?, vistaMes: Boolean) {
    val alto = LocalSize.current.height
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(abrirApp(context)),
        verticalAlignment = if (alto < TAM_MEDIANO.height) Alignment.CenterVertically else Alignment.Top
    ) {
        when {
            alto < TAM_MEDIANO.height -> VistaCompacta(context, datos)
            alto < TAM_ALTO.height -> VistaCompleta(context, datos, vistaMes, filas = 2, conPestanas = false)
            alto < TAM_MUY_ALTO.height -> VistaCompleta(context, datos, vistaMes, filas = 3, conPestanas = true)
            else -> VistaCompleta(context, datos, vistaMes, filas = MAX_FILAS, conPestanas = true)
        }
    }
}

/** 3×1: "Por pagar este mes" con el importe grande y el próximo cobro (etiqueta ámbar si es ya). */
@Composable
private fun VistaCompacta(context: Context, datos: DatosWidget?) {
    val colores = GlanceTheme.colors
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LogoApp(context, 20.dp)
        Spacer(GlanceModifier.width(6.dp))
        Text(
            text = context.getString(R.string.widget_left_this_month),
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = colores.onSurfaceVariant, fontSize = 11.sp),
            maxLines = 1
        )
    }
    Text(
        text = datos?.porPagar ?: "—",
        style = TextStyle(color = colores.onSurface, fontSize = 24.sp, fontWeight = FontWeight.Bold),
        maxLines = 1
    )
    val proximo = datos?.semana?.firstOrNull()
    when {
        datos == null -> TextoSecundario(context.getString(R.string.widget_no_data))
        proximo == null -> TextoSecundario(context.getString(R.string.widget_no_charges_week))
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            LogoServicio(proximo.nombre, datos.logos[proximo.nombre], 18.dp)
            Spacer(GlanceModifier.width(6.dp))
            Text(
                text = "${proximo.nombre} · ${formatearImporte(proximo.importe, proximo.moneda)}",
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = colores.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            Spacer(GlanceModifier.width(6.dp))
            EtiquetaFecha(context, datos.hoy.daysUntil(proximo.fecha))
        }
    }
}

/**
 * Widget grande: cabecera (logo, mes, "+", actualizar), lo que queda por pagar con la barra del
 * mes, pestañas opcionales y la lista de cobros como tarjetas pulsables.
 */
@Composable
private fun VistaCompleta(context: Context, datos: DatosWidget?, vistaMes: Boolean, filas: Int, conPestanas: Boolean) {
    val colores = GlanceTheme.colors
    Cabecera(context, datos)
    Spacer(GlanceModifier.height(6.dp))

    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = datos?.porPagar ?: "—",
            style = TextStyle(color = colores.onSurface, fontSize = 24.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        datos?.totalMes?.let { total ->
            Spacer(GlanceModifier.width(6.dp))
            Text(
                text = context.getString(R.string.widget_of_total, total),
                modifier = GlanceModifier.padding(bottom = 3.dp),
                style = TextStyle(color = colores.onSurfaceVariant, fontSize = 12.sp),
                maxLines = 1
            )
        }
    }
    datos?.progreso?.let { progreso ->
        Spacer(GlanceModifier.height(6.dp))
        LinearProgressIndicator(
            progress = progreso,
            modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp),
            color = colores.primary,
            backgroundColor = colores.surfaceVariant
        )
    }
    Spacer(GlanceModifier.height(10.dp))

    if (datos == null) {
        TextoSecundario(context.getString(R.string.widget_no_data))
        return
    }
    // Sin pestañas (3×2) siempre los próximos 7 días: es lo más útil en poco espacio.
    val mostrarMes = conPestanas && vistaMes
    if (conPestanas) {
        Pestanas(context, mostrarMes)
        Spacer(GlanceModifier.height(8.dp))
    }

    val lista = if (mostrarMes) datos.mes else datos.semana
    if (lista.isEmpty()) {
        TextoSecundario(
            context.getString(if (mostrarMes) R.string.widget_no_charges_month else R.string.widget_no_charges_week)
        )
        return
    }
    // Glance admite como mucho 10 hijos por Column: las tarjetas van en su propia columna.
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        lista.take(filas).forEachIndexed { i, cobro ->
            if (i > 0) Spacer(GlanceModifier.height(4.dp))
            TarjetaCobro(context, cobro, datos.hoy, datos.logos[cobro.nombre])
        }
    }
    val restantes = lista.size - filas
    if (restantes > 0) {
        Spacer(GlanceModifier.height(4.dp))
        TextoSecundario(context.resources.getQuantityString(R.plurals.widget_more_upcoming, restantes, restantes))
    }
}

/**
 * Marca bien visible: logo de SuscriptWallet a 28 dp + nombre de la app y "Por pagar en
 * diciembre"; a la derecha, botones redondos "+" (nueva suscripción) y actualizar.
 */
@Composable
private fun Cabecera(context: Context, datos: DatosWidget?) {
    val colores = GlanceTheme.colors
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LogoApp(context, 28.dp)
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = context.getString(R.string.app_name),
                style = TextStyle(color = colores.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Text(
                text = datos?.let { context.getString(R.string.widget_left_in_month, nombreDelMes(context, it.hoy)) }
                    ?: context.getString(R.string.widget_left_this_month),
                style = TextStyle(color = colores.onSurfaceVariant, fontSize = 10.sp),
                maxLines = 1
            )
        }
        BotonRedondo(
            icono = R.drawable.ic_widget_add,
            descripcion = context.getString(R.string.widget_new_subscription),
            accion = actionStartActivity(intentNuevaSuscripcion(context))
        )
        Spacer(GlanceModifier.width(6.dp))
        BotonRedondo(
            icono = R.drawable.ic_widget_refresh,
            descripcion = context.getString(R.string.widget_refresh),
            accion = actionRunCallback<AccionRefrescarWidget>()
        )
    }
}

/** Pestañas "7 días" / "Este mes": cambian la lista sin abrir la app. */
@Composable
private fun Pestanas(context: Context, mostrarMes: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Pestana(context.getString(R.string.widget_tab_week), seleccionada = !mostrarMes, vistaMes = false)
        Spacer(GlanceModifier.width(6.dp))
        Pestana(context.getString(R.string.widget_tab_month), seleccionada = mostrarMes, vistaMes = true)
    }
}

@Composable
private fun Pestana(texto: String, seleccionada: Boolean, vistaMes: Boolean) {
    val colores = GlanceTheme.colors
    Text(
        text = texto,
        modifier = GlanceModifier
            .background(if (seleccionada) colores.primary else colores.surfaceVariant)
            .cornerRadius(12.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clickable(actionRunCallback<AccionCambiarVista>(actionParametersOf(ParamVistaMes to vistaMes))),
        style = TextStyle(
            color = if (seleccionada) colores.onPrimary else colores.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        ),
        maxLines = 1
    )
}

/** Un cobro como tarjeta: logo del servicio, nombre, cuándo (ámbar si es ya) e importe. Abre su ficha. */
@Composable
private fun TarjetaCobro(context: Context, cobro: CobroPrevisto, hoy: LocalDate, logo: Bitmap?) {
    val colores = GlanceTheme.colors
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(colores.surfaceVariant)
            .cornerRadius(14.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clickable(actionStartActivity(intentAbrirSuscripcion(context, cobro.suscripcionId))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LogoServicio(cobro.nombre, logo, 30.dp)
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = cobro.nombre,
                style = TextStyle(color = colores.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            EtiquetaFecha(context, hoy.daysUntil(cobro.fecha))
        }
        Spacer(GlanceModifier.width(6.dp))
        Text(
            text = formatearImporte(cobro.importe, cobro.moneda),
            style = TextStyle(color = colores.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    }
}

/** "Hoy" / "Mañana" en etiqueta ámbar; "En 5 días" en texto secundario. */
@Composable
private fun EtiquetaFecha(context: Context, dias: Int) {
    val texto = textoDiasRelativo(context, dias)
    if (dias <= DIAS_URGENTE) {
        Text(
            text = texto,
            modifier = GlanceModifier
                .background(ColorUrgenteFondo)
                .cornerRadius(6.dp)
                .padding(horizontal = 6.dp, vertical = 1.dp),
            style = TextStyle(color = ColorUrgente, fontSize = 10.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    } else {
        Text(
            text = texto,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
            maxLines = 1
        )
    }
}

/** Botón circular con icono teñido del color del texto. */
@Composable
private fun BotonRedondo(icono: Int, descripcion: String, accion: Action) {
    val colores = GlanceTheme.colors
    Box(
        modifier = GlanceModifier
            .size(30.dp)
            .background(colores.surfaceVariant)
            .cornerRadius(15.dp)
            .clickable(accion),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(icono),
            contentDescription = descripcion,
            colorFilter = ColorFilter.tint(colores.onSurface),
            modifier = GlanceModifier.size(16.dp)
        )
    }
}

/** Logo real del servicio (ya viene redondeado y con fondo blanco) o, si no hay, su inicial. */
@Composable
private fun LogoServicio(nombre: String, logo: Bitmap?, tam: Dp) {
    if (logo != null) {
        Image(
            provider = ImageProvider(logo),
            contentDescription = null,
            modifier = GlanceModifier.size(tam)
        )
        return
    }
    val colores = GlanceTheme.colors
    Box(
        modifier = GlanceModifier
            .size(tam)
            .background(colores.primaryContainer)
            .cornerRadius(tam / 4),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = nombre.trim().take(1).uppercase(),
            style = TextStyle(
                color = colores.onPrimaryContainer,
                fontSize = if (tam < 24.dp) 10.sp else 13.sp,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun LogoApp(context: Context, tam: Dp) {
    Image(
        provider = ImageProvider(R.drawable.widget_logo),
        contentDescription = context.getString(R.string.app_name),
        modifier = GlanceModifier.size(tam).cornerRadius(tam * 2 / 9)
    )
}

@Composable
private fun TextoSecundario(texto: String) {
    Text(
        text = texto,
        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
        maxLines = 1
    )
}

// ───────────────────────────── Acciones ─────────────────────────────

private fun abrirApp(context: Context) = actionStartActivity(Intent(context, MainActivity::class.java))

private fun intentBase(context: Context, ruta: String): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        // URI propia: hace único cada intent (los extras no distinguen PendingIntents; sin ella
        // todas las tarjetas abrirían la misma suscripción). MainActivity solo atiende subia://gmail.
        data = Uri.parse("subia://widget/$ruta")
    }

/** Abre la ficha de la suscripción: mismo extra que los avisos ([MainActivity.EXTRA_SUSCRIPCION_ID]). */
private fun intentAbrirSuscripcion(context: Context, suscripcionId: Long): Intent =
    intentBase(context, "suscripcion/$suscripcionId").apply {
        if (suscripcionId > 0) putExtra(MainActivity.EXTRA_SUSCRIPCION_ID, suscripcionId)
    }

/** Abre el formulario de alta ([MainActivity.EXTRA_NUEVA_SUSCRIPCION]). */
private fun intentNuevaSuscripcion(context: Context): Intent =
    intentBase(context, "nueva").putExtra(MainActivity.EXTRA_NUEVA_SUSCRIPCION, true)

/** Nombre del mes en el idioma de la app, tal y como va en mitad de frase ("diciembre", "December"). */
private fun nombreDelMes(context: Context, hoy: LocalDate): String {
    val locale = context.resources.configuration.locales[0]
    return hoy.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, locale)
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

/** Botón "Actualizar": vuelve a leer la caché y repinta (al cambiar de día "Mañana" pasa a "Hoy"). */
class AccionRefrescarWidget : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        ResumenWidget().update(context, glanceId)
    }
}

private val ParamVistaMes = ActionParameters.Key<Boolean>("vista_mes")

/** Pestañas "7 días / Este mes": guarda la elegida y repinta todas las instancias. */
class AccionCambiarVista : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val vistaMes = parameters[ParamVistaMes] ?: false
        withContext(Dispatchers.IO) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_VISTA_MES, vistaMes) }
        }
        ResumenWidget().updateAll(context)
    }
}

/** Receiver que registra el widget en el sistema. */
class ResumenWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ResumenWidget()
}
