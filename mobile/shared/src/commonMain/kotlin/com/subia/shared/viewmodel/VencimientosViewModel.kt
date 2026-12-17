package com.subia.shared.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.subia.shared.cache.CacheRepository
import com.subia.shared.model.MarcarHechoRequest
import com.subia.shared.model.NuevaSuscripcionRequest
import com.subia.shared.model.PlantillaVencimiento
import com.subia.shared.model.TipoVencimiento
import com.subia.shared.model.Vencimiento
import com.subia.shared.model.VencimientoRequest
import com.subia.shared.model.siguienteFecha
import com.subia.shared.model.sugerenciaTras
import com.subia.shared.network.ApiException
import com.subia.shared.network.SessionExpiredException
import com.subia.shared.repository.CategoryRepository
import com.subia.shared.repository.SubscriptionRepository
import com.subia.shared.repository.VencimientoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Clave de caché de la lista completa de vencimientos (la lee también el aviso en segundo plano). */
const val CLAVE_CACHE_VENCIMIENTOS = "vencimientos"

sealed interface VencimientosUiState {
    data object Loading : VencimientosUiState
    /** [pendientes]: solo los PENDIENTES, por fecha ascendente. */
    data class Success(val pendientes: List<Vencimiento>, val isRefreshing: Boolean = false) : VencimientosUiState
    data class Error(val causa: ErrorRemoto) : VencimientosUiState
    data class Offline(val pendientes: List<Vencimiento>) : VencimientosUiState
    data object SesionExpirada : VencimientosUiState
}

/** Resultado de crear, editar, borrar o marcar hecho (la UI cierra el formulario o avisa del error). */
sealed interface OperacionVencimiento {
    data object Libre : OperacionVencimiento
    data object EnCurso : OperacionVencimiento
    /** [sugerencia]: id de la plantilla que se propone añadir a continuación (solo tras crear). */
    data class Hecha(val sugerencia: String? = null) : OperacionVencimiento
    data class Fallida(val causa: ErrorRemoto) : OperacionVencimiento
}

/**
 * Lista de vencimientos y todas sus operaciones (la lista, el formulario y los diálogos viven en
 * la misma pantalla). Caché stale-while-revalidate como [SuscripcionesViewModel].
 *
 * Seguro, IBI e impuesto con importe crean un gasto anual enlazado (`subscriptionId`): al crear
 * se da de alta antes el gasto, al editar importe o fecha se actualiza y al borrar la UI pregunta
 * si se borra también. Cada cambio de gastos se avisa con [SuscripcionesCambios].
 */
class VencimientosViewModel(
    private val repository: VencimientoRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val categoryRepository: CategoryRepository,
    private val cacheRepository: CacheRepository
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    private val _uiState = MutableStateFlow<VencimientosUiState>(VencimientosUiState.Loading)
    val uiState: StateFlow<VencimientosUiState> = _uiState.asStateFlow()

    private val _operacion = MutableStateFlow<OperacionVencimiento>(OperacionVencimiento.Libre)
    val operacion: StateFlow<OperacionVencimiento> = _operacion.asStateFlow()

    /** Lista completa del servidor (pendientes y hechos), la misma que se guarda en caché. */
    private var todos: List<Vencimiento> = emptyList()

    init {
        cargar()
    }

    fun cargar() {
        viewModelScope.launch {
            if (todos.isEmpty()) {
                cacheRepository.getString(CLAVE_CACHE_VENCIMIENTOS)?.takeIf { it.isNotBlank() }?.let { texto ->
                    runCatching { json.decodeFromString<List<Vencimiento>>(texto) }.getOrNull()?.let { todos = it }
                }
            }
            if (todos.isNotEmpty() || _uiState.value is VencimientosUiState.Success) emitir(isRefreshing = true)
            else _uiState.value = VencimientosUiState.Loading

            repository.getAll()
                .onSuccess { guardar(it) }
                .onFailure { error ->
                    _uiState.value = when {
                        error is SessionExpiredException -> VencimientosUiState.SesionExpirada
                        todos.isNotEmpty() -> VencimientosUiState.Offline(pendientes(todos))
                        else -> VencimientosUiState.Error(ErrorRemoto.desde(error))
                    }
                }
        }
    }

    /** Crea un vencimiento de [plantilla]. Seguro/IBI/impuesto con importe crean antes su gasto anual. */
    fun crear(plantilla: PlantillaVencimiento, request: VencimientoRequest) = ejecutar {
        val importe = request.importe?.takeIf { plantilla.creaGasto && it > 0 }
        val gastoId = if (importe == null) null else crearGasto(plantilla.categoriaGasto, request, importe).getOrElse { return@ejecutar Result.failure(it) }
        repository.create(request.copy(subscriptionId = gastoId ?: request.subscriptionId))
            .onFailure {
                // Sin vencimiento el gasto quedaría suelto y se duplicaría al reintentar.
                gastoId?.let { id -> subscriptionRepository.delete(id) }
            }
            .map { creado ->
                guardar(todos + creado)
                if (gastoId != null) SuscripcionesCambios.notificar()
                sugerenciaTras(plantilla.id)
            }
    }

    /** Guarda los cambios de [original]; si está enlazado y cambian importe o fecha, actualiza el gasto. */
    fun actualizar(original: Vencimiento, request: VencimientoRequest) = ejecutar {
        val enviado = sincronizarGasto(original, request.copy(subscriptionId = original.subscriptionId))
            .getOrElse { return@ejecutar Result.failure(it) }
        repository.update(original.id, enviado).map { actualizado ->
            guardar(todos.map { if (it.id == original.id) actualizado else it })
            null
        }
    }

    /** Borra [v] y, si [tambienGasto], su gasto anual enlazado. */
    fun borrar(v: Vencimiento, tambienGasto: Boolean) = ejecutar {
        repository.delete(v.id).map {
            guardar(todos.filterNot { it.id == v.id })
            val gastoId = v.subscriptionId
            if (tambienGasto && gastoId != null) {
                // Un 404 (ya borrado en la web) no es un error para el usuario.
                subscriptionRepository.delete(gastoId)
                SuscripcionesCambios.notificar()
            }
            null
        }
    }

    /**
     * Cierra [v] con fecha [fechaHecho] y crea el siguiente con [siguienteFecha]. DNI y carné usan
     * [nuevaFecha] (la nueva caducidad que pide la UI). El siguiente conserva el gasto enlazado.
     */
    fun marcarHecho(v: Vencimiento, fechaHecho: LocalDate, nuevaFecha: LocalDate? = null) = ejecutar {
        val siguiente = (nuevaFecha ?: siguienteFecha(v, fechaHecho))?.let { fecha ->
            v.aRequest().copy(
                fecha = fecha.toString(),
                fechaBase = if (v.tipo == TipoVencimiento.REVISION) fechaHecho.toString() else v.fechaBase
            )
        }
        repository.marcarHecho(v.id, MarcarHechoRequest(fechaHecho.toString(), siguiente)).map { r ->
            guardar(todos.filterNot { it.id == v.id } + listOfNotNull(r.cerrado, r.siguiente))
            null
        }
    }

    /** La UI ya ha reaccionado al resultado de la última operación. */
    fun consumirOperacion() {
        _operacion.value = OperacionVencimiento.Libre
    }

    private fun ejecutar(bloque: suspend () -> Result<String?>) {
        if (_operacion.value == OperacionVencimiento.EnCurso) return
        _operacion.value = OperacionVencimiento.EnCurso
        viewModelScope.launch {
            bloque()
                .onSuccess { _operacion.value = OperacionVencimiento.Hecha(it) }
                .onFailure { error ->
                    if (error is SessionExpiredException) _uiState.value = VencimientosUiState.SesionExpirada
                    _operacion.value = OperacionVencimiento.Fallida(ErrorRemoto.desde(error))
                }
        }
    }

    private suspend fun crearGasto(categoria: String?, request: VencimientoRequest, importe: Double): Result<Long> {
        val categoriaId = categoryRepository.getAll().getOrNull()
            ?.firstOrNull { it.nombre.trim().equals(categoria, ignoreCase = true) }?.id
        return subscriptionRepository.create(
            NuevaSuscripcionRequest(
                nombre = request.nombre,
                precio = importe,
                moneda = "EUR",
                periodoFacturacion = "YEARLY",
                fechaRenovacion = request.fecha,
                categoriaId = categoriaId,
                activa = true,
                intervaloMeses = 12,
                fechaInicio = "",
                fechaFin = ""
            )
        ).map { it.id }
    }

    /**
     * Si [original] tiene gasto enlazado y cambian importe o fecha, actualiza ese gasto. Si el gasto
     * ya no existe (borrado en la web), se suelta el enlace: el servidor rechazaría el id.
     */
    private suspend fun sincronizarGasto(original: Vencimiento, request: VencimientoRequest): Result<VencimientoRequest> {
        val id = original.subscriptionId ?: return Result.success(request)
        if (request.importe == original.importe && request.fecha == original.fecha) return Result.success(request)
        val sub = subscriptionRepository.getById(id).getOrElse { error ->
            return if (error is ApiException && error.statusCode == 404) Result.success(request.copy(subscriptionId = null))
            else Result.failure(error)
        }
        return subscriptionRepository.update(
            id,
            NuevaSuscripcionRequest(
                nombre = sub.nombre,
                descripcion = sub.descripcion,
                precio = request.importe?.takeIf { it > 0 } ?: sub.precio,
                moneda = sub.moneda,
                periodoFacturacion = sub.periodoFacturacion,
                fechaRenovacion = request.fecha,
                categoriaId = sub.categoriaId,
                activa = sub.activa,
                notas = sub.notas,
                esPrueba = sub.esPrueba,
                fechaFinPrueba = sub.fechaFinPrueba,
                intervaloMeses = sub.intervaloMeses,
                fechaInicio = sub.fechaInicio.orEmpty(),
                fechaFin = sub.fechaFin.orEmpty()
            )
        ).map {
            SuscripcionesCambios.notificar()
            request
        }
    }

    private fun guardar(lista: List<Vencimiento>) {
        todos = lista
        cacheRepository.saveString(CLAVE_CACHE_VENCIMIENTOS, json.encodeToString(lista))
        cacheRepository.saveTimestamp(CLAVE_CACHE_VENCIMIENTOS)
        emitir()
    }

    private fun emitir(isRefreshing: Boolean = false) {
        _uiState.value = VencimientosUiState.Success(pendientes(todos), isRefreshing)
    }

    private fun pendientes(lista: List<Vencimiento>): List<Vencimiento> =
        lista.filter { it.pendiente }.sortedBy { it.fecha }
}
