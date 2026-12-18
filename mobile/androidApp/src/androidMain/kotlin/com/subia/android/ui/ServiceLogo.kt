package com.subia.android.ui

import com.subia.shared.model.Category
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.subia.android.ui.theme.Violet600

/**
 * Muestra el logo de un servicio con fallback en cascada:
 *  1. iconUrl del catálogo (si existe)
 *  2. icon.horse (gratuito, fiable)
 *  3. Google Favicons (sz=128, muy amplia cobertura)
 *  4. Icono de la categoría (o la inicial) en su color, sobre un fondo suave del mismo color
 */
@Composable
fun ServiceLogo(
    nombre: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    domain: String? = null,
    iconUrl: String? = null,
    /** Pasar `null` cuando ya hay un Text con el nombre al lado (TalkBack no lo repite). */
    contentDescription: String? = null,
    /** Da color e icono al logo de reserva cuando el servicio no tiene logo real. */
    categoria: Category? = null
) {
    val resolvedDomain = domain?.takeIf { it.isNotBlank() } ?: getLogoDomain(nombre)
    val shape = RoundedCornerShape(size * 0.3f)

    if (resolvedDomain.isEmpty() && iconUrl.isNullOrBlank()) {
        LogoFallback(nombre, size, shape, modifier, categoria)
        return
    }

    val urls = remember(resolvedDomain, iconUrl) {
        buildList {
            if (!iconUrl.isNullOrBlank()) add(iconUrl)
            if (resolvedDomain.isNotEmpty()) {
                add("https://icon.horse/icon/$resolvedDomain")
                add("https://www.google.com/s2/favicons?domain=$resolvedDomain&sz=128")
            }
        }
    }
    var intentoActual by remember(resolvedDomain) { mutableIntStateOf(0) }

    if (intentoActual >= urls.size) {
        LogoFallback(nombre, size, shape, modifier, categoria)
        return
    }

    val context = LocalContext.current
    // El avance al siguiente fallback se hace en el listener onError de Coil
    // (callback fuera de la fase de composición). Hacerlo dentro del slot `error`
    // mutaría estado durante la composición → recomposición en bucle / crash.
    val request = remember(urls, intentoActual) {
        ImageRequest.Builder(context)
            .data(urls[intentoActual])
            .listener(onError = { _, _ -> intentoActual++ })
            .build()
    }

    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Color.White),
        loading = { LogoFallback(nombre, size, shape, modifier, categoria) },
        error = { LogoFallback(nombre, size, shape, modifier, categoria) }
    )
}

@Composable
private fun LogoFallback(
    nombre: String,
    size: Dp,
    shape: Shape,
    modifier: Modifier = Modifier,
    categoria: Category? = null
) {
    val color = categoria?.color?.let(::colorHex) ?: colorForLetter(nombre.firstOrNull()?.uppercaseChar() ?: '?')
    val icono = categoria?.let { iconoCategoria(it.nombre) }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        if (icono != null) {
            Icon(icono, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.5f))
        } else {
            Text(
                text = (nombre.firstOrNull()?.uppercaseChar() ?: '?').toString(),
                color = color,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.42f).sp
            )
        }
    }
}

/** "#eab308" → Color; null si el servidor manda algo que no es un hex de 6 cifras. */
private fun colorHex(hex: String): Color? =
    hex.removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }

/** Icono por el nombre de la categoría (las de serie están en español; las propias caen a la inicial). */
private fun iconoCategoria(nombre: String): ImageVector? {
    val n = nombre.lowercase()
    return when {
        "stream" in n -> Icons.Rounded.Movie
        "músic" in n || "music" in n -> Icons.Rounded.MusicNote
        n == "ia" || "inteligencia" in n -> Icons.Rounded.AutoAwesome
        "software" in n -> Icons.Rounded.Widgets
        "cloud" in n || "nube" in n -> Icons.Rounded.Cloud
        "gaming" in n || "juego" in n -> Icons.Rounded.SportsEsports
        "seguridad" in n -> Icons.Rounded.Lock
        "noticia" in n || "lectura" in n -> Icons.AutoMirrored.Rounded.MenuBook
        "salud" in n || "deporte" in n -> Icons.Rounded.FitnessCenter
        "desarrollo" in n -> Icons.Rounded.Code
        "prueba" in n -> Icons.Rounded.HourglassTop
        "finanz" in n -> Icons.Rounded.Savings
        "educa" in n -> Icons.Rounded.School
        "creativ" in n || "foto" in n -> Icons.Rounded.PhotoCamera
        "citas" in n || "social" in n -> Icons.Rounded.Favorite
        "hogar" in n || "suministro" in n -> Icons.Rounded.Home
        "seguro" in n -> Icons.Rounded.Shield
        "telecom" in n -> Icons.Rounded.Wifi
        "transporte" in n -> Icons.Rounded.DirectionsCar
        "belleza" in n -> Icons.Rounded.Spa
        "préstamo" in n || "prestamo" in n -> Icons.Rounded.AccountBalance
        else -> null
    }
}

private fun colorForLetter(c: Char): Color {
    val colors = listOf(
        Violet600, Color(0xFF8B5CF6), Color(0xFFEC4899),
        Color(0xFF14B8A6), Color(0xFFF59E0B), Color(0xFF10B981),
        Color(0xFFEF4444), Color(0xFF3B82F6), Color(0xFFF97316)
    )
    return colors[c.code % colors.size]
}
