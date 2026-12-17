package com.subia.shared.di

import com.subia.shared.cache.CacheRepository
import com.subia.shared.network.ApiClient
import com.subia.shared.repository.AuthRepository
import com.subia.shared.repository.CatalogRepository
import com.subia.shared.repository.CategoryRepository
import com.subia.shared.repository.DashboardRepository
import com.subia.shared.repository.GmailScanRepository
import com.subia.shared.repository.GmailScanRepositoryImpl
import com.subia.shared.repository.SubscriptionRepository
import com.subia.shared.repository.VencimientoRepository
import com.subia.shared.viewmodel.AuthViewModel
import com.subia.shared.viewmodel.CatalogoViewModel
import com.subia.shared.viewmodel.CategoriasViewModel
import com.subia.shared.viewmodel.DashboardViewModel
import com.subia.shared.viewmodel.GmailScanViewModel
import com.subia.shared.viewmodel.SuscripcionFormViewModel
import com.subia.shared.viewmodel.SuscripcionesViewModel
import com.subia.shared.viewmodel.VencimientosViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Módulo Koin con todas las dependencias compartidas entre Android e iOS.
 * [apiBaseUrl] se inyecta desde BuildConfig en cada plataforma.
 * [isDebug] controla si el log HTTP está activo; debe ser `BuildConfig.DEBUG` de la plataforma.
 */
fun sharedModule(apiBaseUrl: String, isDebug: Boolean = false) = module {
    // Red
    single { ApiClient(baseUrl = apiBaseUrl, tokenStorage = get(), isDebug = isDebug) }

    // Caché persistente — Settings se provee desde androidModule (PlatformSettingsFactory)
    single { CacheRepository(get()) }

    // Repositorios
    single { AuthRepository(get(), get()) }
    single { DashboardRepository(get()) }
    single { SubscriptionRepository(get()) }
    single { CategoryRepository(get()) }
    single { CatalogRepository(get()) }
    single { VencimientoRepository(get()) }
    single<GmailScanRepository> { GmailScanRepositoryImpl(get()) }

    // ViewModels
    viewModel { AuthViewModel(get(), get<CacheRepository>()) }
    viewModel { DashboardViewModel(get(), get(), get(), get()) }
    viewModel { SuscripcionesViewModel(get(), get(), get()) }
    viewModel { SuscripcionFormViewModel(get(), get(), get()) }
    viewModel {
        val auth = get<AuthRepository>()
        CategoriasViewModel(get(), esAdmin = { auth.esAdmin() })
    }
    viewModel { CatalogoViewModel(get(), get()) }
    viewModel { GmailScanViewModel(get()) }
    viewModel { VencimientosViewModel(get(), get(), get(), get()) }
}
