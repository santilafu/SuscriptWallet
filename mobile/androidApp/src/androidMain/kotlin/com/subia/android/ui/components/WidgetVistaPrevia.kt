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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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

/**
 * Réplica en Compose del widget grande (ver widget/ResumenWidget) sobre un trozo de "fondo de
 * pantalla": se usa en el tutorial y en Ajustes para enseñar cómo queda antes de añadirlo.
 * Mismos colores que el widget con la paleta de la app (primaryContainer) y el ámbar de aviso
 * para lo que se cobra mañana.
 */
@Composable
fun WidgetVistaPrevia(modifier: Modifier = Modifier) {
    val colores = MaterialTheme.colorScheme
    val fondoPantalla = Brush.linearGradient(
        listOf(colores.primary.copy(alpha = 0.35f), colores.tertiary.copy(alpha = 0.25f))
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(fondoPantalla)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = colores.primaryContainer,
            shadowElevation = 6.dp
        ) {
            Column(Modifier.padding(14.dp)) {
                CabeceraEjemplo()
                Text(
                    text = formatearImporte(cobrosEjemplo.sumOf { it.importe } + 48.0, "EUR"),
                    color = colores.onPrimaryContainer,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.widget_upcoming_title),
                    color = colores.onPrimaryContainer,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                cobrosEjemplo.forEach { FilaEjemplo(it) }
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
            modifier = Modifier.size(18.dp).clip(RoundedCornerShape(5.dp))
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.widget_monthly_label),
            color = colores.onPrimaryContainer,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.Filled.Refresh,
            contentDescription = null,
            tint = colores.onPrimaryContainer,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun FilaEjemplo(cobro: CobroEjemplo) {
    val colores = MaterialTheme.colorScheme
    val context = LocalContext.current
    val urgente = cobro.dias <= 1
    val textoDias = when {
        cobro.dias <= 0 -> stringResource(R.string.day_today)
        cobro.dias == 1 -> stringResource(R.string.day_tomorrow)
        else -> context.resources.getQuantityString(R.plurals.in_n_days, cobro.dias, cobro.dias)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = cobro.nombre,
            color = colores.onPrimaryContainer,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = formatearImporte(cobro.importe, "EUR"),
            color = colores.onPrimaryContainer,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = textoDias,
            color = if (urgente) colores.warning else colores.onPrimaryContainer,
            fontSize = 11.sp,
            fontWeight = if (urgente) FontWeight.Bold else FontWeight.Normal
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
