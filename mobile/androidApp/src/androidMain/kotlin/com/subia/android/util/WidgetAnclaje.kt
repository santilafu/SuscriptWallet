package com.subia.android.util

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.subia.android.widget.ResumenWidgetReceiver

/**
 * Añadir el widget a la pantalla de inicio desde la propia app (Android 8+, minSdk 26).
 *
 * `requestPinAppWidget` muestra el diálogo del launcher ("¿Añadir widget?"); la respuesta del
 * usuario no vuelve a la app, así que el estado se comprueba con [estaAnadido] al volver
 * (onResume). Hay launchers que no lo admiten ([sePuedeAnclar] = false): entonces se explican
 * los pasos a mano.
 */
object WidgetAnclaje {

    private fun componente(context: Context) = ComponentName(context, ResumenWidgetReceiver::class.java)

    /** true si el launcher deja añadir widgets desde la app. */
    fun sePuedeAnclar(context: Context): Boolean =
        runCatching { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }.getOrDefault(false)

    /** true si el usuario ya tiene al menos un widget de SuscriptWallet en su pantalla de inicio. */
    fun estaAnadido(context: Context): Boolean =
        runCatching { AppWidgetManager.getInstance(context).getAppWidgetIds(componente(context)).isNotEmpty() }
            .getOrDefault(false)

    /** Pide al launcher que añada el widget. Devuelve false si no se pudo pedir. */
    fun anclar(context: Context): Boolean =
        sePuedeAnclar(context) && runCatching {
            AppWidgetManager.getInstance(context).requestPinAppWidget(componente(context), null, null)
        }.getOrDefault(false)
}
