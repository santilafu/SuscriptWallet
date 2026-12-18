package com.subia.android.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CardMembership
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.subia.android.R
import com.subia.android.ui.components.EmptyState
import com.subia.android.ui.components.ErrorState
import com.subia.android.ui.components.formatearFechaMedia
import com.subia.android.ui.components.nombreMesLargo
import com.subia.android.ui.components.textoErrorRemoto
import com.subia.android.ui.theme.Violet600
import com.subia.android.ui.theme.success
import com.subia.android.ui.theme.urgent
import com.subia.android.util.fechaIsoLegible
import com.subia.shared.model.EstadoVencimiento
import com.subia.shared.model.FormularioVencimiento
import com.subia.shared.model.PlantillaVencimiento
import com.subia.shared.model.PlantillasVencimiento
import com.subia.shared.model.TipoVencimiento
import com.subia.shared.model.Vencimiento
import com.subia.shared.model.VencimientoRequest
import com.subia.shared.model.diasHasta
import com.subia.shared.model.estadoVisible
import com.subia.shared.model.fechaGarantia
import com.subia.shared.model.primeroDelMes
import com.subia.shared.model.proximaItv
import com.subia.shared.viewmodel.OperacionVencimiento
import com.subia.shared.viewmodel.VencimientosUiState
import com.subia.shared.viewmodel.VencimientosViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.koin.compose.viewmodel.koinViewModel

/**
 * Pestaña Vencimientos: lista de lo que caduca (solo pendientes, por fecha), catálogo de
 * plantillas, formulario corto, marcar como hecho y borrar. Todo vive en esta pantalla con un
 * único [VencimientosViewModel]; el formulario y el catálogo son diálogos sobre la lista.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VencimientosScreen(
    onSesionExpirada: () -> Unit,
    viewModel: VencimientosViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val operacion by viewModel.operacion.collectAsState()
    val hoy = rememberHoy()

    var catalogoAbierto by rememberSaveable { mutableStateOf(false) }
    var formPlantilla by rememberSaveable { mutableStateOf<String?>(null) }
    var formEditarId by rememberSaveable { mutableStateOf<Long?>(null) }
    var hechoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var borrarId by rememberSaveable { mutableStateOf<Long?>(null) }
    var sugerencia by rememberSaveable { mutableStateOf<String?>(null) }
    var errorTexto by rememberSaveable { mutableStateOf<String?>(null) }

    val lista = when (val s = uiState) {
        is VencimientosUiState.Success -> s.pendientes
        is VencimientosUiState.Offline -> s.pendientes
        else -> emptyList()
    }
    val abrirAlta: (String) -> Unit = { id -> formEditarId = null; formPlantilla = id }

    // Resultado de guardar/borrar/marcar: cierra lo abierto y propone la sugerencia, o avisa del
    // error en un diálogo (un Snackbar quedaría tapado por el formulario a pantalla completa).
    val textoFallo = (operacion as? OperacionVencimiento.Fallida)?.let { textoErrorRemoto(it.causa, R.string.venc_error_save) }
    LaunchedEffect(operacion) {
        when (val op = operacion) {
            is OperacionVencimiento.Hecha -> {
                formPlantilla = null
                formEditarId = null
                hechoId = null
                borrarId = null
                sugerencia = op.sugerencia
                viewModel.consumirOperacion()
            }
            is OperacionVencimiento.Fallida -> {
                errorTexto = textoFallo
                viewModel.consumirOperacion()
            }
            else -> Unit
        }
    }
    val enCurso = operacion == OperacionVencimiento.EnCurso

    Scaffold(
        floatingActionButton = {
            if (lista.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { catalogoAbierto = true },
                    containerColor = Violet600,
                    elevation = FloatingActionButtonDefaults.elevation(4.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add), tint = Color.White)
                }
            }
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = (uiState as? VencimientosUiState.Success)?.isRefreshing == true,
            onRefresh = { viewModel.cargar() },
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            when (val state = uiState) {
                is VencimientosUiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                is VencimientosUiState.Success, is VencimientosUiState.Offline -> {
                    if (lista.isEmpty()) {
                        EmptyState(
                            icon = Icons.Outlined.Event,
                            titulo = stringResource(R.string.venc_empty_title),
                            subtitulo = stringResource(R.string.venc_empty_subtitle),
                            actionLabel = stringResource(R.string.venc_add_first),
                            onAction = { catalogoAbierto = true }
                        )
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            if (state is VencimientosUiState.Offline) BannerOffline(stringResource(R.string.offline_data))
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(lista, key = { it.id }) { v ->
                                    FilaVencimiento(
                                        v = v,
                                        hoy = hoy,
                                        onEditar = { formPlantilla = null; formEditarId = v.id },
                                        onHecho = { hechoId = v.id }
                                    )
                                }
                            }
                        }
                    }
                }
                is VencimientosUiState.Error -> ErrorState(
                    mensaje = textoErrorRemoto(state.causa, R.string.venc_error_load),
                    onRetry = { viewModel.cargar() }
                )
                is VencimientosUiState.SesionExpirada -> LaunchedEffect(Unit) { onSesionExpirada() }
            }
        }
    }

    if (catalogoAbierto) {
        CatalogoPlantillas(
            onElegir = { id -> catalogoAbierto = false; abrirAlta(id) },
            onCerrar = { catalogoAbierto = false }
        )
    }

    val editando = formEditarId?.let { id -> lista.firstOrNull { it.id == id } }
    val plantillaForm = editando?.let { PlantillasVencimiento.deTipo(it.tipo) } ?: PlantillasVencimiento.porId(formPlantilla)
    if (plantillaForm != null) {
        key(plantillaForm.id, editando?.id) {
            FormularioVencimientoDialog(
                plantilla = plantillaForm,
                original = editando,
                hoy = hoy,
                enCurso = enCurso,
                onGuardar = { request ->
                    if (editando != null) viewModel.actualizar(editando, request) else viewModel.crear(plantillaForm, request)
                },
                onBorrar = editando?.let { v -> { borrarId = v.id } },
                onCerrar = { formPlantilla = null; formEditarId = null }
            )
        }
    }

    lista.firstOrNull { it.id == hechoId }?.let { v ->
        DialogoHecho(
            v = v,
            hoy = hoy,
            enCurso = enCurso,
            onConfirmar = { fechaHecho, nuevaFecha -> viewModel.marcarHecho(v, fechaHecho, nuevaFecha) },
            onCerrar = { hechoId = null }
        )
    }

    lista.firstOrNull { it.id == borrarId }?.let { v ->
        val enlazado = v.subscriptionId != null
        AlertDialog(
            onDismissRequest = { borrarId = null },
            title = { Text(stringResource(R.string.venc_delete_title, v.nombre)) },
            text = if (enlazado) ({ Text(stringResource(R.string.venc_delete_with_expense)) }) else null,
            confirmButton = {
                TextButton(enabled = !enCurso, onClick = { viewModel.borrar(v, tambienGasto = enlazado) }) {
                    Text(stringResource(if (enlazado) R.string.venc_delete_both else R.string.delete))
                }
            },
            dismissButton = {
                if (enlazado) {
                    TextButton(enabled = !enCurso, onClick = { viewModel.borrar(v, tambienGasto = false) }) {
                        Text(stringResource(R.string.venc_delete_only))
                    }
                } else {
                    TextButton(onClick = { borrarId = null }) { Text(stringResource(R.string.cancel)) }
                }
            }
        )
    }

    errorTexto?.let { texto ->
        AlertDialog(
            onDismissRequest = { errorTexto = null },
            text = { Text(texto) },
            confirmButton = { TextButton(onClick = { errorTexto = null }) { Text(stringResource(R.string.accept)) } }
        )
    }

    sugerencia?.let { id ->
        AlertDialog(
            onDismissRequest = { sugerencia = null },
            title = { Text(stringResource(R.string.venc_suggest_title, stringResource(nombrePlantilla(id)))) },
            confirmButton = {
                TextButton(onClick = { sugerencia = null; abrirAlta(id) }) { Text(stringResource(R.string.add)) }
            },
            dismissButton = {
                TextButton(onClick = { sugerencia = null }) { Text(stringResource(R.string.venc_suggest_later)) }
            }
        )
    }
}

@Composable
private fun FilaVencimiento(v: Vencimiento, hoy: LocalDate, onEditar: () -> Unit, onHecho: () -> Unit) {
    val fecha = v.fechaLocal
    val dias = fecha?.let { diasHasta(it, hoy) }
    val relativo = when {
        dias == null -> ""
        dias == 0 -> stringResource(R.string.venc_due_today)
        dias > 0 -> pluralStringResource(R.plurals.venc_due_in_days, dias, dias)
        else -> pluralStringResource(R.plurals.venc_overdue_days, -dias, -dias)
    }
    val (colorEstado, textoEstado) = when (estadoVisible(v, hoy)) {
        EstadoVencimiento.VENCIDO -> MaterialTheme.colorScheme.error to R.string.venc_status_overdue
        EstadoVencimiento.PROXIMO -> MaterialTheme.colorScheme.urgent to R.string.venc_status_soon
        EstadoVencimiento.AL_DIA -> MaterialTheme.colorScheme.success to R.string.venc_status_ok
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
            .clickable(onClick = onEditar)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(colorEstado.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(iconoVencimiento(v.tipo, null), contentDescription = null, tint = colorEstado)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(v.nombre, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(fecha?.let { formatearFechaMedia(it) } ?: v.fecha, relativo.ifEmpty { null }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            // Color y texto: el estado no depende solo del color (daltonismo, TalkBack).
            Surface(shape = RoundedCornerShape(50), color = colorEstado.copy(alpha = 0.12f)) {
                Text(
                    stringResource(textoEstado),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorEstado,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        IconButton(onClick = onHecho) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = stringResource(R.string.venc_mark_done), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogoPlantillas(onElegir: (String) -> Unit, onCerrar: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onCerrar) {
        // Título dentro de la lista (no como hermano): la LazyColumn no necesita weight.
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(
                    stringResource(R.string.venc_catalog_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
            }
            items(PlantillasVencimiento.todas, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text(stringResource(nombrePlantilla(p.id))) },
                    leadingContent = { Icon(iconoVencimiento(p.tipo, p.id), contentDescription = null) },
                    modifier = Modifier.clickable { onElegir(p.id) }
                )
            }
        }
    }
}

/**
 * Formulario corto: solo los campos que pide la [plantilla]. Pantalla completa sobre la lista.
 * El estado vive en `rememberSaveable` (sobrevive a la rotación); al guardar se construye la
 * petición entera y el ViewModel decide si toca crear o actualizar el gasto enlazado.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormularioVencimientoDialog(
    plantilla: PlantillaVencimiento,
    original: Vencimiento?,
    hoy: LocalDate,
    enCurso: Boolean,
    onGuardar: (VencimientoRequest) -> Unit,
    onBorrar: (() -> Unit)?,
    onCerrar: () -> Unit
) {
    val nombrePorDefecto = stringResource(nombrePlantilla(plantilla.id))
    var nombre by rememberSaveable { mutableStateOf(original?.nombre ?: nombrePorDefecto) }
    var fecha by rememberSaveable { mutableStateOf(original?.fecha) }
    var fechaBase by rememberSaveable { mutableStateOf(original?.fechaBase) }
    var importe by rememberSaveable { mutableStateOf(original?.importe?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty()) }
    var mes by rememberSaveable { mutableStateOf(original?.fechaLocal?.monthNumber) }
    var cadaMeses by rememberSaveable { mutableStateOf(original?.cadaMeses ?: plantilla.cadaMeses) }
    var aniosX by rememberSaveable { mutableStateOf(original?.cadaMeses?.takeIf { it > 12 && it % 12 == 0 }?.div(12)?.toString() ?: "2") }
    var diasAviso by rememberSaveable { mutableStateOf((original?.diasAviso ?: plantilla.diasAviso).toString()) }
    var nota by rememberSaveable { mutableStateOf(original?.nota.orEmpty()) }

    val f = plantilla.formulario
    // Revisión: la próxima es la última + cada; mes de cobro: el día 1 del mes elegido (al editar
    // sin cambiar el mes se conserva la fecha guardada para no saltar un año).
    val fechaFinal: String? = when (f) {
        FormularioVencimiento.REVISION -> fechaBase?.let { b -> runCatching { LocalDate.parse(b).plus(cadaMeses ?: 12, DateTimeUnit.MONTH).toString() }.getOrNull() }
        FormularioVencimiento.MES_COBRO -> mes?.let { m -> if (original != null && m == original.fechaLocal?.monthNumber) original.fecha else primeroDelMes(m, hoy).toString() }
        else -> fecha
    }
    val importeNum = importe.trim().replace(',', '.').let { if (it.isEmpty()) null else it.toDoubleOrNull() }
    val importeValido = importe.isBlank() || (importeNum != null && importeNum in 0.0..999_999.99)
    val diasNum = diasAviso.toIntOrNull()?.takeIf { it in 0..365 }
    val cadaFinal = cadaMeses.let { c ->
        if (f == FormularioVencimiento.OTRO && c != null && c > 12) aniosX.toIntOrNull()?.takeIf { it in 2..100 }?.times(12) else c
    }
    val valido = nombre.isNotBlank() && fechaFinal != null && diasNum != null && importeValido &&
        !(f == FormularioVencimiento.OTRO && cadaMeses != null && cadaFinal == null)

    Dialog(onDismissRequest = onCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    // Al editar, el nombre guardado: el servidor solo guarda el tipo y varias plantillas lo comparten.
                    title = { Text(original?.nombre ?: nombrePorDefecto, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onCerrar) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel)) }
                    },
                    actions = {
                        if (onBorrar != null) {
                            IconButton(onClick = onBorrar, enabled = !enCurso) {
                                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
                            }
                        }
                        TextButton(
                            enabled = valido && !enCurso,
                            onClick = {
                                onGuardar(
                                    VencimientoRequest(
                                        tipo = original?.tipo ?: plantilla.tipo,
                                        nombre = nombre.trim().take(100),
                                        fecha = fechaFinal ?: return@TextButton,
                                        fechaBase = fechaBase.takeIf { f in CON_FECHA_BASE },
                                        diasAviso = diasNum ?: return@TextButton,
                                        importe = if (f == FormularioVencimiento.SEGURO || f == FormularioVencimiento.MES_COBRO) importeNum else original?.importe,
                                        nota = nota.trim().take(500).ifEmpty { null },
                                        cadaMeses = cadaFinal,
                                        subscriptionId = original?.subscriptionId
                                    )
                                )
                            }
                        ) { Text(stringResource(R.string.save)) }
                    }
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = nombre,
                        onValueChange = { nombre = it.take(100) },
                        label = { Text(stringResource(if (f == FormularioVencimiento.GARANTIA) R.string.venc_product else R.string.venc_name_label)) },
                        supportingText = { Text(stringResource(R.string.venc_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    when (f) {
                        FormularioVencimiento.ITV -> {
                            CampoFecha(stringResource(R.string.venc_next_itv), fecha) { fecha = it }
                            CampoFecha(stringResource(R.string.venc_registration_date), fechaBase) { iso ->
                                fechaBase = iso
                                fecha = proximaItv(plantilla.tipo, LocalDate.parse(iso), hoy, estricto = false).toString()
                            }
                        }
                        FormularioVencimiento.CADUCIDAD -> CampoFecha(stringResource(R.string.venc_expiry_date), fecha) { fecha = it }
                        FormularioVencimiento.SEGURO -> {
                            CampoFecha(stringResource(R.string.venc_renewal_date), fecha) { fecha = it }
                            CampoImporte(R.string.venc_yearly_amount, importe, importeValido, crea = original == null) { importe = it }
                        }
                        FormularioVencimiento.MES_COBRO -> {
                            SelectorMes(mes) { mes = it }
                            CampoImporte(R.string.venc_amount, importe, importeValido, crea = original == null) { importe = it }
                        }
                        FormularioVencimiento.GARANTIA -> {
                            CampoFecha(stringResource(R.string.venc_purchase_date), fechaBase) { iso ->
                                fechaBase = iso
                                fecha = fechaGarantia(LocalDate.parse(iso)).toString()
                            }
                            CampoFecha(stringResource(R.string.venc_warranty_end), fecha) { fecha = it }
                        }
                        FormularioVencimiento.REVISION -> {
                            CampoFecha(stringResource(R.string.venc_last_service), fechaBase) { fechaBase = it }
                            Text(stringResource(R.string.venc_every), style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(12, 24, 60).forEach { meses ->
                                    FilterChip(
                                        selected = cadaMeses == meses,
                                        onClick = { cadaMeses = meses },
                                        label = { Text(pluralStringResource(R.plurals.venc_years, meses / 12, meses / 12)) }
                                    )
                                }
                            }
                            fechaFinal?.let {
                                Text(
                                    stringResource(R.string.venc_date) + ": " + fechaIsoLegible(it),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FormularioVencimiento.OTRO -> {
                            CampoFecha(stringResource(R.string.venc_date), fecha) { fecha = it }
                            Text(stringResource(R.string.venc_repeat), style = MaterialTheme.typography.labelLarge)
                            // Modo de repetición: null no, 1 mensual, 12 anual, >12 cada X años.
                            val opciones = listOf(null to R.string.venc_repeat_no, 1 to R.string.venc_repeat_monthly, 12 to R.string.venc_repeat_yearly, 24 to R.string.venc_repeat_years)
                            // Se desplaza en horizontal si no cabe (fuente grande, francés).
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                opciones.forEach { (valor, texto) ->
                                    val seleccionado = if (valor == 24) (cadaMeses ?: 0) > 12 else cadaMeses == valor
                                    FilterChip(selected = seleccionado, onClick = { cadaMeses = valor }, label = { Text(stringResource(texto)) })
                                }
                            }
                            if ((cadaMeses ?: 0) > 12) {
                                OutlinedTextField(
                                    value = aniosX,
                                    onValueChange = { aniosX = it.filter(Char::isDigit).take(3) },
                                    label = { Text(stringResource(R.string.venc_years_count)) },
                                    isError = cadaFinal == null,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = diasAviso,
                        onValueChange = { diasAviso = it.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.venc_notice_days)) },
                        isError = diasNum == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nota,
                        onValueChange = { nota = it.take(500) },
                        label = { Text(stringResource(R.string.venc_note)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/** Formularios en los que `fechaBase` significa algo (matriculación, compra, última revisión). */
private val CON_FECHA_BASE = setOf(FormularioVencimiento.ITV, FormularioVencimiento.GARANTIA, FormularioVencimiento.REVISION)

@Composable
private fun CampoImporte(@StringRes etiqueta: Int, valor: String, valido: Boolean, crea: Boolean, onCambio: (String) -> Unit) {
    OutlinedTextField(
        value = valor,
        onValueChange = { onCambio(it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(10)) },
        label = { Text(stringResource(etiqueta)) },
        isError = !valido,
        supportingText = if (crea) ({ Text(stringResource(R.string.venc_amount_creates_expense)) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorMes(mes: Int?, onElegir: (Int) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it }) {
        OutlinedTextField(
            value = mes?.let { nombreMesLargo(it) }.orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.venc_charge_month)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(abierto) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            (1..12).forEach { m ->
                DropdownMenuItem(text = { Text(nombreMesLargo(m)) }, onClick = { onElegir(m); abierto = false })
            }
        }
    }
}

/** Campo de fecha de solo lectura: al tocarlo abre el selector (ISO `yyyy-MM-dd`). */
@Composable
private fun CampoFecha(etiqueta: String, fechaIso: String?, onElegida: (String) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    val fuente = remember { MutableInteractionSource() }
    LaunchedEffect(fuente) {
        fuente.interactions.collectLatest { if (it is PressInteraction.Release) abierto = true }
    }
    OutlinedTextField(
        value = fechaIsoLegible(fechaIso),
        onValueChange = {},
        readOnly = true,
        label = { Text(etiqueta) },
        trailingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null) },
        interactionSource = fuente,
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (abierto) SelectorDeFecha(fechaIso.orEmpty(), onElegida = onElegida, onCerrar = { abierto = false })
}

/**
 * Marcar como hecho: una sola fecha. Por defecto hoy ("¿Cuándo lo hiciste?"); DNI y carné piden
 * la nueva fecha de caducidad (el siguiente no se puede calcular) y se cierran con fecha de hoy.
 */
@Composable
private fun DialogoHecho(
    v: Vencimiento,
    hoy: LocalDate,
    enCurso: Boolean,
    onConfirmar: (LocalDate, LocalDate?) -> Unit,
    onCerrar: () -> Unit
) {
    val pideCaducidad = v.tipo == TipoVencimiento.DNI || v.tipo == TipoVencimiento.CARNE
    var fecha by rememberSaveable { mutableStateOf(if (pideCaducidad) null else hoy.toString()) }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(stringResource(if (pideCaducidad) R.string.venc_new_expiry else R.string.venc_done_question)) },
        text = {
            CampoFecha(stringResource(if (pideCaducidad) R.string.venc_expiry_date else R.string.venc_date), fecha) { fecha = it }
        },
        confirmButton = {
            TextButton(
                enabled = fecha != null && !enCurso,
                onClick = {
                    val elegida = LocalDate.parse(fecha ?: return@TextButton)
                    if (pideCaducidad) onConfirmar(hoy, elegida) else onConfirmar(elegida, null)
                }
            ) { Text(stringResource(R.string.accept)) }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Nombre visible de cada plantilla (y nombre prerrellenado del formulario). */
@StringRes
internal fun nombrePlantilla(id: String): Int = when (id) {
    "ITV_COCHE" -> R.string.venc_tpl_ITV_COCHE
    "ITV_MOTO" -> R.string.venc_tpl_ITV_MOTO
    "DNI" -> R.string.venc_tpl_DNI
    "CARNE" -> R.string.venc_tpl_CARNE
    "SEGURO_COCHE" -> R.string.venc_tpl_SEGURO_COCHE
    "SEGURO_MOTO" -> R.string.venc_tpl_SEGURO_MOTO
    "SEGURO_CASA" -> R.string.venc_tpl_SEGURO_CASA
    "SEGURO_VIDA" -> R.string.venc_tpl_SEGURO_VIDA
    "SEGURO_OTRO" -> R.string.venc_tpl_SEGURO_OTRO
    "IBI" -> R.string.venc_tpl_IBI
    "IMPUESTO_CIRCULACION" -> R.string.venc_tpl_IMPUESTO_CIRCULACION
    "GARANTIA" -> R.string.venc_tpl_GARANTIA
    "REVISION_CALDERA" -> R.string.venc_tpl_REVISION_CALDERA
    "REVISION_AIRE" -> R.string.venc_tpl_REVISION_AIRE
    else -> R.string.venc_tpl_OTRO
}

/** Icono por plantilla (catálogo) o, sin ella, por tipo (lista). */
private fun iconoVencimiento(tipo: String, plantillaId: String?): ImageVector = when (plantillaId) {
    "SEGURO_CASA" -> Icons.Outlined.Home
    "SEGURO_VIDA" -> Icons.Outlined.FavoriteBorder
    "SEGURO_MOTO" -> Icons.Outlined.TwoWheeler
    "REVISION_CALDERA" -> Icons.Outlined.LocalFireDepartment
    "REVISION_AIRE" -> Icons.Outlined.AcUnit
    else -> when (tipo) {
        TipoVencimiento.ITV_COCHE -> Icons.Outlined.DirectionsCar
        TipoVencimiento.ITV_MOTO -> Icons.Outlined.TwoWheeler
        TipoVencimiento.DNI -> Icons.Outlined.Badge
        TipoVencimiento.CARNE -> Icons.Outlined.CardMembership
        TipoVencimiento.SEGURO -> Icons.Outlined.Shield
        TipoVencimiento.IMPUESTO -> Icons.Outlined.Receipt
        TipoVencimiento.GARANTIA -> Icons.Outlined.Verified
        TipoVencimiento.REVISION -> Icons.Outlined.Build
        else -> Icons.Outlined.Event
    }
}
