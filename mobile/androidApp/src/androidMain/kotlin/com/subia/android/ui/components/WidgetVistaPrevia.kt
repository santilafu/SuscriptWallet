package com.subia.android.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.subia.android.R
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.subia.android.ui.theme.success
import com.subia.android.ui.theme.warning
import com.subia.android.util.WidgetAnclaje

/** Cobro de ejemplo de la vista previa: nombre, importe y días que faltan. */
private data class CobroEjemplo(val nombre: String, val importe: Double, val dias: Int)

private val cobrosEjemplo = listOf(
    CobroEjemplo("Netflix", 12.99, 1),
    CobroEjemplo("Spotify", 10.99, 3),
    CobroEjemplo("iCloud", 1.99, 6)
)
private const val TOTAL_MES_EJEMPLO = 112.40
private const val POR_PAGAR_EJEMPLO = 73.97

/**
 * Réplica en Compose del widget (ver widget/ResumenWidget) sobre un trozo de "fondo de
 * pantalla": se usa en el tutorial y en Ajustes para enseñar cómo queda antes de añadirlo.
 * Mismos colores y piezas que el widget: superficie del tema, barra del mes, pestañas, tarjetas
 * de cobro y la etiqueta ámbar de lo que se cobra mañana.
 */
@Composable
fun WidgetVistaPrevia(modifier: Modifier = Modifier) {
    val colores = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(colores.primary.copy(alpha = 0.45f), colores.tertiary.copy(alpha = 0.30f))))
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colores.surface,
            shadowElevation = 8.dp
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                CabeceraEjemplo()
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatearImporte(POR_PAGAR_EJEMPLO, "EUR"),
                        color = colores.onSurface,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.widget_of_total, formatearImporte(TOTAL_MES_EJEMPLO, "EUR")),
                        color = colores.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { ((TOTAL_MES_EJEMPLO - POR_PAGAR_EJEMPLO) / TOTAL_MES_EJEMPLO).toFloat() },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = colores.primary,
                    trackColor = colores.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PestanaEjemplo(stringResource(R.string.widget_tab_week), seleccionada = true)
                    PestanaEjemplo(stringResource(R.string.widget_tab_month), seleccionada = false)
                }
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    cobrosEjemplo.forEach { TarjetaEjemplo(it) }
                }
            }
        }
    }
}

@Composable
private fun CabeceraEjemplo() {
    val colores = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(R.drawable.widget_logo),
            contentDescription = null,
            modifier = Modifier.size(20.dp).clip(RoundedCornerShape(5.dp))
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                color = colores.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = stringResource(R.string.widget_left_this_month),
                color = colores.onSurfaceVariant,
                fontSize = 10.sp
            )
        }
        BotonRedondoEjemplo(Icons.Filled.Add)
        Spacer(Modifier.width(6.dp))
        BotonRedondoEjemplo(Icons.Filled.Refresh)
    }
}

@Composable
private fun BotonRedondoEjemplo(icono: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        modifier = Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(icono, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun PestanaEjemplo(texto: String, seleccionada: Boolean) {
    val colores = MaterialTheme.colorScheme
    Text(
        text = texto,
        color = if (seleccionada) colores.onPrimary else colores.onSurfaceVariant,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (seleccionada) colores.primary else colores.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

@Composable
private fun TarjetaEjemplo(cobro: CobroEjemplo) {
    val colores = MaterialTheme.colorScheme
    val context = LocalContext.current
    val urgente = cobro.dias <= 1
    val textoDias = when {
        cobro.dias <= 0 -> stringResource(R.string.day_today)
        cobro.dias == 1 -> stringResource(R.string.day_tomorrow)
        else -> context.resources.getQuantityString(R.plurals.in_n_days, cobro.dias, cobro.dias)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colores.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(colores.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = cobro.nombre.take(1),
                color = colores.onPrimaryContainer,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = cobro.nombre,
                color = colores.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (urgente) {
                Text(
                    text = textoDias,
                    color = colores.warning,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colores.warning.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            } else {
                Text(text = textoDias, color = colores.onSurfaceVariant, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = formatearImporte(cobro.importe, "EUR"),
            color = colores.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Botón para añadir el widget con un toque y su estado:
 * - Ya añadido → "Ya está en tu pantalla de inicio" (verde).
 * - Pedido → "Confirma en el aviso del sistema" hasta que el usuario vuelva a la app.
 * - Launcher sin soporte de anclaje → los pasos para añadirlo a mano.
 * El estado se relee en cada onResume: el diálogo del launcher no devuelve resultado.
 */
@Composable
fun BotonAnadirWidget(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val sePuede = remember { WidgetAnclaje.sePuedeAnclar(context) }
    var anadido by remember { mutableStateOf(WidgetAnclaje.estaAnadido(context)) }
    var pedido by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        anadido = WidgetAnclaje.estaAnadido(context)
        if (anadido) pedido = false
        onPauseOrDispose { }
    }

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            anadido -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.success,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.widget_added),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            sePuede -> {
                FilledTonalButton(
                    onClick = { pedido = WidgetAnclaje.anclar(context) },
                    enabled = !pedido,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(if (pedido) R.string.widget_add_confirm else R.string.widget_add_action),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            else -> Text(
                text = stringResource(R.string.widget_manual_steps),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
