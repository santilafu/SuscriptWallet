package com.subia.controller.api

import com.subia.dto.api.ApiResponse
import com.subia.dto.api.VencimientoDto
import com.subia.dto.api.VencimientoHechoDto
import com.subia.dto.api.VencimientoHechoRequestDto
import com.subia.dto.api.VencimientoRequestDto
import com.subia.model.Vencimiento
import com.subia.repository.UserRepository
import com.subia.service.VencimientoService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDate
import java.time.format.DateTimeParseException

@RestController
@RequestMapping("/api/vencimientos")
class ApiVencimientoController(
    private val vencimientoService: VencimientoService,
    private val userRepository: UserRepository
) {

    private fun resolveUserId(jwt: Jwt): Long =
        userRepository.findByEmail(jwt.subject)?.id
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado")

    @GetMapping
    fun listAll(@AuthenticationPrincipal jwt: Jwt): ApiResponse<List<VencimientoDto>> =
        ApiResponse(data = vencimientoService.findAll(resolveUserId(jwt)).map { it.toDto() })

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody req: VencimientoRequestDto
    ): ApiResponse<VencimientoDto> =
        ApiResponse(data = vencimientoService.create(req.toEntity(), resolveUserId(jwt)).toDto())

    @PutMapping("/{id}")
    fun update(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: Long,
        @Valid @RequestBody req: VencimientoRequestDto
    ): ApiResponse<VencimientoDto> =
        ApiResponse(data = vencimientoService.update(id, req.toEntity(), resolveUserId(jwt)).toDto())

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@AuthenticationPrincipal jwt: Jwt, @PathVariable id: Long) {
        vencimientoService.delete(id, resolveUserId(jwt))
    }

    @PostMapping("/{id}/hecho")
    fun marcarHecho(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: Long,
        @Valid @RequestBody req: VencimientoHechoRequestDto
    ): ApiResponse<VencimientoHechoDto> {
        val (cerrado, siguiente) = vencimientoService.marcarHecho(
            id, resolveUserId(jwt), parseFecha(req.fechaHecho, "fechaHecho")!!, req.siguiente?.toEntity()
        )
        return ApiResponse(data = VencimientoHechoDto(cerrado.toDto(), siguiente?.toDto()))
    }

    private fun VencimientoRequestDto.toEntity() = Vencimiento(
        tipo = tipo, nombre = nombre,
        fecha = parseFecha(fecha, "fecha") ?: throw IllegalArgumentException("fecha es obligatoria"),
        fechaBase = parseFecha(fechaBase, "fechaBase"),
        diasAviso = diasAviso, importe = importe, nota = nota, cadaMeses = cadaMeses,
        subscriptionId = subscriptionId
    )

    /** Vacío o null = sin fecha; formato no válido = 400 (IllegalArgumentException), no 500. */
    private fun parseFecha(raw: String?, campo: String): LocalDate? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return try {
            LocalDate.parse(value)
        } catch (ex: DateTimeParseException) {
            throw IllegalArgumentException("$campo debe tener formato yyyy-MM-dd")
        }
    }

    private fun Vencimiento.toDto() = VencimientoDto(
        id = id, tipo = tipo.name, nombre = nombre, fecha = fecha.toString(),
        fechaBase = fechaBase?.toString(), diasAviso = diasAviso, importe = importe, nota = nota,
        estado = estado.name, cadaMeses = cadaMeses, subscriptionId = subscriptionId,
        fechaHecho = fechaHecho?.toString()
    )
}
