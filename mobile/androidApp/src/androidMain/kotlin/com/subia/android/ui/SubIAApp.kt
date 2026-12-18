package com.subia.android.ui

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.outlined.Home
import com.subia.android.ui.components.tamConTope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.subia.android.widget.actualizarWidgetResumen
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import kotlinx.coroutines.flow.first
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.toRoute
import com.subia.android.R
import com.subia.android.util.Funciones
import com.subia.android.navigation.CatalogoRoute
import com.subia.android.navigation.CategoriasRoute
import com.subia.android.navigation.DashboardRoute
import com.subia.android.navigation.GmailScanRoute
import com.subia.android.navigation.LoginRoute
import com.subia.android.navigation.OnboardingRoute
import com.subia.android.navigation.ResumenAnualRoute
import com.subia.android.navigation.SettingsRoute
import com.subia.android.navigation.SuscripcionDetalleRoute
import com.subia.android.navigation.SuscripcionFormRoute
import com.subia.android.navigation.SuscripcionesRoute
import com.subia.android.navigation.VencimientosRoute
import com.subia.android.navigation.ruta
import com.subia.android.ui.screens.CatalogoScreen
import com.subia.android.ui.screens.CategoriasScreen
import com.subia.android.ui.screens.DashboardScreen
import com.subia.android.ui.screens.GmailScanScreen
import com.subia.android.ui.screens.LoginScreen
import com.subia.android.ui.screens.OnboardingScreen
import com.subia.android.ui.screens.ResumenAnualScreen
import com.subia.android.ui.screens.SettingsScreen
import com.subia.android.ui.screens.SuscripcionDetalleScreen
import com.subia.android.ui.screens.SuscripcionFormScreen
import com.subia.android.ui.screens.SuscripcionesScreen
import com.subia.android.ui.screens.VencimientosScreen
import com.subia.android.util.OnboardingPrefs
import com.subia.android.worker.ProgramadorAvisos
import com.subia.shared.viewmodel.AuthViewModel
import com.subia.shared.viewmodel.destinoInicial
import com.subia.shared.viewmodel.GmailScanViewModel
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.compose.viewmodel.koinViewModel

private data class NavItem(val route: Any, val icon: ImageVector, val iconSel: ImageVector, val labelRes: Int)

/** Tope de crecimiento de las etiquetas de la barra inferior con la fuente grande del sistema. */
private const val ESCALA_MAXIMA_ETIQUETA_NAV = 1.3f

/** Clave del SavedStateHandle de la lista: nº de suscripciones añadidas desde Gmail. */
private const val KEY_GMAIL_ADDED = "gmail_added"

/**
 * Cuatro pestañas: Inicio · Suscripciones · Catálogo · Vencimientos. Categorías vive en Ajustes
 * (es una lista de gestión, no un destino de uso diario) y Ajustes se abre desde la TopAppBar.
 */
private val bottomNavItems = listOf(
    NavItem(DashboardRoute, Icons.Outlined.Home, Icons.Rounded.Home, R.string.nav_home),
    NavItem(SuscripcionesRoute, Icons.Outlined.CreditCard, Icons.Rounded.CreditCard, R.string.nav_subscriptions),
    NavItem(CatalogoRoute, Icons.Outlined.GridView, Icons.Rounded.GridView, R.string.nav_catalog),
    NavItem(VencimientosRoute, Icons.Outlined.CalendarMonth, Icons.Rounded.CalendarMonth, R.string.nav_due_dates)
)

/** Composable raíz: gestiona NavHost, barra superior con el título de la sección y barra inferior. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubIAApp(
    navController: NavHostController,
    startDestination: Any,
    authViewModel: AuthViewModel,
    gmailReturnStatus: String? = null,
    onGmailReturnConsumed: () -> Unit = {},
    suscripcionDesdeAviso: Long? = null,
    onSuscripcionDesdeAvisoConsumida: () -> Unit = {},
    vencimientosDesdeAviso: Boolean = false,
    onVencimientosDesdeAvisoConsumido: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    // Cuando la sesión expire, forzar vuelta al login
    LaunchedEffect(isLoggedIn) {
        if (!isLoggedIn) {
            navController.navigate(LoginRoute) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    // Cierre de sesión (botón de Ajustes o sesión caducada): además de los tokens y la caché
    // de datos (AuthViewModel), fuera los avisos programados, los de la bandeja y su registro;
    // si no, el siguiente usuario del móvil recibiría avisos de esta cuenta (N-06). Los avisos
    // se limpian tras borrar los tokens (ver AuthViewModel.logout). Un aviso tocado pendiente
    // de abrir tampoco debe abrirse en la sesión del siguiente usuario.
    val contextoApp = context.applicationContext
    val ambito = rememberCoroutineScope()
    val cerrarSesion: () -> Unit = {
        onSuscripcionDesdeAvisoConsumida()
        onVencimientosDesdeAvisoConsumido()
        authViewModel.logout(trasBorrarSesion = {
            ProgramadorAvisos.alCerrarSesion(contextoApp)
            // La caché ya está vacía: el widget deja de mostrar el gasto y los cobros de la
            // cuenta que acaba de salir (antes seguían ahí hasta el siguiente refresco).
            ambito.launch { actualizarWidgetResumen(contextoApp) }
        })
    }

    // Toque en un aviso de cobro: abre el detalle de esa suscripción en cuanto haya sesión y el
    // grafo haya salido del login (al arrancar en frío isLoggedIn empieza en false).
    LaunchedEffect(suscripcionDesdeAviso, isLoggedIn) {
        val id = suscripcionDesdeAviso ?: return@LaunchedEffect
        if (!isLoggedIn) return@LaunchedEffect
        navController.currentBackStackEntryFlow.first { !it.destination.hasRoute(LoginRoute::class) }
        navController.navigate(SuscripcionDetalleRoute(id)) { launchSingleTop = true }
        onSuscripcionDesdeAvisoConsumida()
    }

    // Toque en un aviso de vencimiento: abre la pestaña Vencimientos (igual que el de cobro).
    LaunchedEffect(vencimientosDesdeAviso, isLoggedIn) {
        if (!vencimientosDesdeAviso || !isLoggedIn) return@LaunchedEffect
        navController.currentBackStackEntryFlow.first { !it.destination.hasRoute(LoginRoute::class) }
        navController.navigate(VencimientosRoute) {
            launchSingleTop = true
            popUpTo(DashboardRoute) { saveState = true }
        }
        onVencimientosDesdeAvisoConsumido()
    }

    // Vuelta del consentimiento de Gmail (subia://gmail/done) cuando la pantalla de detección
    // ya no está en el back stack (el sistema mató la app mientras el usuario estaba en el
    // navegador): se abre la pantalla, que consume el estado y pide los resultados (G-07).
    LaunchedEffect(gmailReturnStatus, isLoggedIn) {
        if (!Funciones.GMAIL || gmailReturnStatus == null || !isLoggedIn) return@LaunchedEffect
        navController.currentBackStackEntryFlow.first() // el grafo ya está montado
        val enGmail = navController.currentBackStackEntry?.destination?.hasRoute(GmailScanRoute::class) == true
        if (!enGmail) navController.navigate(GmailScanRoute) { launchSingleTop = true }
    }

    // Iconos de las barras del sistema: el login es siempre oscuro (marca), también con el
    // sistema en claro, y con iconos oscuros la hora y la batería quedaban invisibles. Un único
    // punto decide la apariencia según el destino; hacerlo en el propio login fallaba porque el
    // onDispose del login saliente restauraba los iconos oscuros después del entrante.
    val enLogin = currentDestination?.hasRoute(LoginRoute::class) != false
    val temaOscuro = isSystemInDarkTheme()
    val vista = LocalView.current
    LaunchedEffect(enLogin, temaOscuro) {
        val ventana = (vista.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(ventana, vista).apply {
            isAppearanceLightStatusBars = !enLogin && !temaOscuro
            isAppearanceLightNavigationBars = !enLogin && !temaOscuro
        }
    }

    // Pestaña activa (null fuera de las tres pestañas → sin barras del shell).
    val seccionActual = currentDestination?.let { dest ->
        bottomNavItems.firstOrNull { item -> dest.hasRoute(item.route::class) }
    }

    Scaffold(
        // Sin las barras del shell (login, onboarding, formularios…) cada pantalla gestiona sus
        // propios insets: si el Scaffold raíz también los aplicase, su fondo asomaría tras la
        // barra de estado y las pantallas con TopAppBar propia tendrían el hueco duplicado.
        contentWindowInsets = if (seccionActual != null) ScaffoldDefaults.contentWindowInsets.conRecorteLateral() else WindowInsets(0),
        topBar = {
            if (seccionActual != null) {
                TopAppBar(
                    windowInsets = TopAppBarDefaults.windowInsets.conRecorteLateral(),
                    title = {
                        // La TopAppBar dice dónde estás; la marca solo vive en Login y en la
                        // tarjeta compartible del resumen anual. En Inicio, fecha y saludo.
                        if (seccionActual.route is DashboardRoute) {
                            CabeceraInicio()
                        } else {
                            Text(
                                text = stringResource(seccionActual.labelRes),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    actions = {
                        IconButton(
                            onClick = { navController.navigate(SettingsRoute) { launchSingleTop = true } },
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(44.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings))
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (seccionActual != null) {
                // Una línea fina arriba separa la barra del contenido, sin elevación tonal.
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    NavigationBar(
                        windowInsets = NavigationBarDefaults.windowInsets.conRecorteLateral(),
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        bottomNavItems.forEach { item ->
                            val label = stringResource(item.labelRes)
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        launchSingleTop = true
                                        restoreState = true
                                        popUpTo(DashboardRoute) { saveState = true }
                                    }
                                },
                                icon = { Icon(if (selected) item.iconSel else item.icon, contentDescription = label) },
                                // Una sola línea, como piden las guías de M3: con fuente 1,5× "Suscripciones"
                                // se partía en dos. La etiqueta crece con la fuente hasta 1,3× y, si aun así
                                // no cabe (pantallas estrechas), se recorta con "…"; el icono conserva el
                                // nombre completo para TalkBack.
                                label = {
                                    Text(
                                        text = label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = tamConTope(
                                            MaterialTheme.typography.labelMedium.fontSize.value,
                                            ESCALA_MAXIMA_ETIQUETA_NAV
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            // consumeWindowInsets: los Scaffold internos (lista, catálogo) no vuelven a sumar
            // la barra de estado que ya ocupa la TopAppBar del shell.
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
            // Transiciones sutiles: fundido + ligero desplazamiento horizontal que insinúa
            // dirección al navegar (push) y al volver (pop), sin resultar intrusivo entre tabs.
            enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 12 } },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { it / 12 } }
        ) {
            composable<LoginRoute> {
                LoginScreen(
                    onLoginSuccess = {
                        // Primer login: onboarding hasta que se termine o se salte; después, Inicio.
                        val destino = destinoInicial(
                            sesionIniciada = true,
                            onboardingCompletado = OnboardingPrefs.isCompleted(context)
                        ).ruta()
                        navController.navigate(destino) {
                            popUpTo(LoginRoute) { inclusive = true }
                        }
                    },
                    viewModel = authViewModel
                )
            }
            composable<DashboardRoute> {
                DashboardScreen(
                    onNavigateToSuscripciones = {
                        navController.navigate(SuscripcionesRoute) {
                            launchSingleTop = true
                            restoreState = true
                            popUpTo(DashboardRoute) { saveState = true }
                        }
                    },
                    onNavigateToResumenAnual = { navController.navigate(ResumenAnualRoute) },
                    // Tocar un logo de la tira de cobros o un cargo del mes abre su detalle
                    onNavigateToDetalle = { id -> navController.navigate(SuscripcionDetalleRoute(id)) },
                    onSesionExpirada = cerrarSesion
                )
            }
            composable<SuscripcionesRoute> { backStackEntry ->
                // Nº de suscripciones añadidas por la detección de Gmail (para el Snackbar).
                val gmailAdded by backStackEntry.savedStateHandle
                    .getStateFlow<Int?>(KEY_GMAIL_ADDED, null).collectAsState()
                SuscripcionesScreen(
                    onNavigateToDetalle = { id -> navController.navigate(SuscripcionDetalleRoute(id)) },
                    onNavigateToNueva = { nombre -> navController.navigate(SuscripcionFormRoute(prefillNombre = nombre)) },
                    onDetectGmail = { navController.navigate(GmailScanRoute) },
                    gmailAdded = gmailAdded,
                    onGmailAddedConsumed = { backStackEntry.savedStateHandle[KEY_GMAIL_ADDED] = null },
                    onSesionExpirada = cerrarSesion
                )
            }
            composable<SuscripcionDetalleRoute> { backStackEntry ->
                val route: SuscripcionDetalleRoute = backStackEntry.toRoute()
                SuscripcionDetalleScreen(
                    suscripcionId = route.id,
                    onNavigateToEditar = { id -> navController.navigate(SuscripcionFormRoute(id)) },
                    onNavigateBack = { navController.popBackStack() },
                    onSesionExpirada = cerrarSesion
                )
            }
            composable<SuscripcionFormRoute> { backStackEntry ->
                val route: SuscripcionFormRoute = backStackEntry.toRoute()
                SuscripcionFormScreen(
                    suscripcionId = route.id,
                    prefillNombre = route.prefillNombre,
                    onSuccess = { navController.popBackStack() },
                    navController = navController
                )
            }
            composable<CategoriasRoute> {
                CategoriasScreen(onBack = { navController.popBackStack() }, onSesionExpirada = cerrarSesion)
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToCategorias = { navController.navigate(CategoriasRoute) },
                    onDetectGmail = { navController.navigate(GmailScanRoute) },
                    // Repetir el tutorial no desmarca el flag: si se sale con "atrás" se vuelve a
                    // Ajustes y el siguiente arranque sigue siendo Inicio (el flag se lee al arrancar).
                    onVerTutorial = { navController.navigate(OnboardingRoute) },
                    onLogout = cerrarSesion
                )
            }
            composable<ResumenAnualRoute> {
                ResumenAnualScreen(onBack = { navController.popBackStack() })
            }
            composable<OnboardingRoute> {
                OnboardingScreen(
                    onFinish = {
                        OnboardingPrefs.setCompleted(context)
                        // Tanto tras el primer login ([Onboarding]) como desde Ajustes
                        // ([Dashboard, Ajustes, Onboarding]) se termina con Inicio como única raíz.
                        navController.navigate(DashboardRoute) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable<GmailScanRoute> {
                val gmailVm: GmailScanViewModel = koinViewModel()
                GmailScanScreen(
                    viewModel = gmailVm,
                    returnStatus = gmailReturnStatus,
                    onReturnConsumed = onGmailReturnConsumed,
                    onDone = { added ->
                        navController.navigate(SuscripcionesRoute) {
                            popUpTo(DashboardRoute)
                            launchSingleTop = true
                        }
                        // La lista (ya en lo alto de la pila) confirma con un Snackbar.
                        navController.currentBackStackEntry?.savedStateHandle?.set(KEY_GMAIL_ADDED, added)
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable<VencimientosRoute> {
                VencimientosScreen(onSesionExpirada = cerrarSesion)
            }
            composable<CatalogoRoute> {
                CatalogoScreen(
                    onSeleccionarItem = { item ->
                        navController.currentBackStackEntry?.savedStateHandle?.set(
                            "catalog_item_json",
                            Json.encodeToString(item)
                        )
                        navController.navigate(SuscripcionFormRoute())
                    },
                    onSesionExpirada = cerrarSesion
                )
            }
        }
    }
}

/** Título de Inicio: la fecha de hoy pequeña y un saludo según la hora (la app no guarda el nombre). */
@Composable
private fun CabeceraInicio() {
    val locale = LocalConfiguration.current.locales[0]
    val (fecha, saludoRes) = remember(locale) {
        val ahora = java.time.LocalDateTime.now()
        val patron = android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
        val texto = ahora.format(java.time.format.DateTimeFormatter.ofPattern(patron, locale))
            .replaceFirstChar { it.titlecase(locale) }
        val saludo = when (ahora.hour) {
            in 6..13 -> R.string.saludo_manana
            in 14..20 -> R.string.saludo_tarde
            else -> R.string.saludo_noche
        }
        texto to saludo
    }
    Column {
        Text(fecha, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            stringResource(saludoRes),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
