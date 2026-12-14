package com.example.myapplication.data.remote

import com.example.myapplication.model.ArchivoItem
import com.example.myapplication.model.Espacio
import com.example.myapplication.model.NotificacionEntity
import com.example.myapplication.model.Reserva
import com.example.myapplication.utils.DateTimeUtils


object EstadoMapper {

    // ---------- Espacio ----------

    fun espacioDesdeBackend(estado: String): String = when (estado.uppercase()) {
        "DISPONIBLE" -> "Disponible"
        "EN_MANTENIMIENTO" -> "Mantenimiento"
        "FUERA_DE_SERVICIO" -> "Fuera de servicio"
        else -> estado
    }

    fun espacioHaciaBackend(estado: String): String = when (estado) {
        "Disponible" -> "DISPONIBLE"
        "Mantenimiento" -> "EN_MANTENIMIENTO"
        "Fuera de servicio" -> "FUERA_DE_SERVICIO"
        else -> estado.uppercase()
    }

    // ---------- Reserva ----------

    fun reservaDesdeBackend(estado: String): String = when (estado.uppercase()) {
        "PENDIENTE" -> "Pendiente"
        "APROBADA" -> "Aprobada"
        "RECHAZADA" -> "Rechazada"
        "CANCELADA" -> "Cancelada"
        "FINALIZADA" -> "Finalizada"
        else -> estado
    }

    fun reservaHaciaBackend(estado: String): String = when (estado) {
        "Pendiente" -> "PENDIENTE"
        "Aprobada" -> "APROBADA"
        "Rechazada" -> "RECHAZADA"
        "Cancelada" -> "CANCELADA"
        "Finalizada" -> "FINALIZADA"
        else -> estado.uppercase()
    }
}


fun EspacioDto.toEspacio(): Espacio = Espacio(
    id = id,
    nombre = nombre,
    tipo = tipo,
    descripcion = descripcion,
    ubicacion = ubicacion,
    capacidad = capacidad,
    horarioFuncionamiento = horarioFuncionamiento,
    estado = EstadoMapper.espacioDesdeBackend(estado)
)

/** Reserva del backend -> entidad Room (espejo local). */
fun ReservaDto.toReservaLocal(usuarioIdLocal: Int): Reserva = Reserva(
    claveReserva = id,
    espacioId = espacioId,
    espacioNombre = espacioNombre,
    usuarioId = usuarioIdLocal,
    fecha = fecha,
    horaInicio = horaInicio,
    horaTermino = horaTermino,
    estado = EstadoMapper.reservaDesdeBackend(estado),
    justificacionRechazo = justificacionRechazo,
    solicitanteNombre = solicitanteNombre,
    perfilSolicitante = perfilSolicitante,
    actividad = actividad,
    cursoGrupo = cursoGrupo,
    asistentes = asistentes,
    observaciones = observaciones
)

/** Archivo remoto del backend -> fila local (sin contenido hasta descargarlo). */
fun ArchivoRemotoDto.toArchivoLocal(): ArchivoItem = ArchivoItem(
    nombre = nombre,
    tipo = tipo ?: ArchivoItem.determinarTipo(nombre),
    reservaId = reservaId ?: "",
    subidoPor = usuarioNombre ?: "",
    usuarioId = usuarioId ?: "",
    fechaSubida = DateTimeUtils.formatearFechaHoraIso(fechaSubida),
    remotoId = id,
    subido = true
)

/** DTO del backend -> entidad Room de notificaciones. */
fun NotificacionDto.toEntity() = NotificacionEntity(
    id = id,
    usuarioId = usuarioId,
    titulo = titulo,
    mensaje = mensaje,
    tipo = tipo,
    fechaEnvio = fechaEnvio,
    leida = leida,
    reservaId = reservaId
)

/** Entidad Room -> DTO para la UI. */
fun NotificacionEntity.toDto() = NotificacionDto(
    id = id,
    usuarioId = usuarioId,
    titulo = titulo,
    mensaje = mensaje,
    tipo = tipo,
    fechaEnvio = fechaEnvio,
    leida = leida,
    reservaId = reservaId
)
