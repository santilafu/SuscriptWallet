package com.subia.shared.repository

import com.subia.shared.model.MarcarHechoRequest
import com.subia.shared.model.MarcarHechoRespuesta
import com.subia.shared.model.Vencimiento
import com.subia.shared.model.VencimientoRequest
import com.subia.shared.network.ApiClient
import com.subia.shared.network.ApiRoutes

/** Repositorio CRUD de vencimientos (`/api/vencimientos`). */
class VencimientoRepository(private val apiClient: ApiClient) {

    suspend fun getAll(): Result<List<Vencimiento>> =
        apiClient.get(ApiRoutes.VENCIMIENTOS)

    suspend fun create(request: VencimientoRequest): Result<Vencimiento> =
        apiClient.post(ApiRoutes.VENCIMIENTOS, request)

    suspend fun update(id: Long, request: VencimientoRequest): Result<Vencimiento> =
        apiClient.put(ApiRoutes.vencimiento(id), request)

    suspend fun delete(id: Long): Result<Unit> =
        apiClient.delete(ApiRoutes.vencimiento(id))

    /** Cierra [id] y crea el siguiente (si [request] lo trae) en una sola transacción del servidor. */
    suspend fun marcarHecho(id: Long, request: MarcarHechoRequest): Result<MarcarHechoRespuesta> =
        apiClient.post(ApiRoutes.vencimientoHecho(id), request)
}
