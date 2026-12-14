package com.example.myapplication

import com.example.myapplication.data.remote.ArchivoRemotoDto
import com.example.myapplication.data.remote.EstadoMapper
import com.example.myapplication.data.remote.NotificacionDto
import com.example.myapplication.data.remote.toArchivoLocal
import com.example.myapplication.data.remote.ReservaRequestDto
import com.example.myapplication.data.remote.toDto
import com.example.myapplication.data.remote.toEntity
import com.example.myapplication.logic.OfflineMensajes
import com.example.myapplication.logic.PasswordLocal
import com.example.myapplication.logic.ValidadorReserva
import com.example.myapplication.model.NotificacionEntity
import com.example.myapplication.model.OperacionPendiente
import com.google.gson.Gson
import com.example.myapplication.utils.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Pruebas unitarias de la lógica del caso (sin Android). */
class ReglasNegocioTest {

    private val feriados = setOf("2026-09-18", "2026-12-25")

    // ---------- DateTimeUtils ----------

    @Test
    fun formatearFecha_dbAUsuario() {
        assertEquals("27/11/2026", DateTimeUtils.formatearFecha("2026-11-27"))
    }

    @Test
    fun formatearFechaParaDb_usuarioADb() {
        assertEquals("2026-11-27", DateTimeUtils.formatearFechaParaDb("27/11/2026"))
    }

    @Test
    fun formatearHora() {
        assertEquals("08:15", DateTimeUtils.formatearHora("08:15"))
    }

    @Test
    fun generarHorariosBloques_cuentaBloques() {
        val bloques = DateTimeUtils.generarHorariosBloques("08:15", "12:00")
        assertEquals(5, bloques.size)
    }

    @Test
    fun generarHorariosBloques_primerBloque() {
        assertEquals("08:15 - 09:00", DateTimeUtils.generarHorariosBloques("08:15", "12:00").first())
    }

    @Test
    fun generarHorariosBloques_ultimoBloque() {
        assertEquals("11:15 - 12:00", DateTimeUtils.generarHorariosBloques("08:15", "12:00").last())
    }

    @Test
    fun calcularHoraTermino() {
        assertEquals("09:00", DateTimeUtils.calcularHoraTermino("08:15"))
    }

    @Test
    fun esDiaHabil_laborable() {
        assertTrue(DateTimeUtils.esDiaHabil(LocalDate.of(2026, 11, 27)))
    }

    @Test
    fun esDiaHabil_sabado() {
        assertFalse(DateTimeUtils.esDiaHabil(LocalDate.of(2026, 11, 28)))
    }

    @Test
    fun esDiaHabil_domingo() {
        assertFalse(DateTimeUtils.esDiaHabil(LocalDate.of(2026, 11, 29)))
    }

    @Test
    fun esDiaHabil_feriadoLegal() {
        assertFalse(DateTimeUtils.esDiaHabil(LocalDate.of(2026, 9, 18), feriados))
    }

    @Test
    fun esDiaHabil_fechaNoFeriadoConFeriadosCargados() {
        assertTrue(DateTimeUtils.esDiaHabil(LocalDate.of(2026, 11, 27), feriados))
    }

    @Test
    fun fechaMinimaHabil_esLaborable() {
        val minima = DateTimeUtils.fechaMinimaHabil(setOf("2999-01-01"))
        assertTrue(minima.dayOfWeek != DayOfWeek.SATURDAY && minima.dayOfWeek != DayOfWeek.SUNDAY)
        assertFalse(minima.isBefore(LocalDate.now().plusDays(1)))
    }

    @Test
    fun esFechaValidaParaReserva_fechaPasada() {
        assertFalse(DateTimeUtils.esFechaValidaParaReserva("2020-01-01", feriados))
    }

    @Test
    fun esFechaValidaParaReserva_feriado() {
        assertFalse(DateTimeUtils.esFechaValidaParaReserva("2999-01-01", setOf("2999-01-01")))
    }

    // ---------- EstadoMapper ----------

    @Test
    fun estadoReservaDesdeBackend_pendiente() {
        assertEquals("Pendiente", EstadoMapper.reservaDesdeBackend("PENDIENTE"))
    }

    @Test
    fun estadoReservaDesdeBackend_aprobada() {
        assertEquals("Aprobada", EstadoMapper.reservaDesdeBackend("APROBADA"))
    }

    @Test
    fun estadoReservaIdaYVuelta() {
        assertEquals("RECHAZADA", EstadoMapper.reservaHaciaBackend(EstadoMapper.reservaDesdeBackend("RECHAZADA")))
    }

    @Test
    fun estadoEspacioDesdeBackend_mantenimiento() {
        assertEquals("Mantenimiento", EstadoMapper.espacioDesdeBackend("EN_MANTENIMIENTO"))
    }

    @Test
    fun estadoEspacioHaciaBackend_disponible() {
        assertEquals("DISPONIBLE", EstadoMapper.espacioHaciaBackend("Disponible"))
    }

    @Test
    fun estadoEspacioHaciaBackend_fueraDeServicio() {
        assertEquals("FUERA_DE_SERVICIO", EstadoMapper.espacioHaciaBackend("Fuera de servicio"))
    }

    @Test
    fun estadoReservaDesdeBackend_finalizada() {
        assertEquals("Finalizada", EstadoMapper.reservaDesdeBackend("FINALIZADA"))
    }

    // ---------- ValidadorReserva ----------

    @Test
    fun validarNombre_menorA3() {
        assertNotNull(ValidadorReserva.validarNombre("Jo"))
    }

    @Test
    fun validarNombre_valido() {
        assertNull(ValidadorReserva.validarNombre("Prof. Carlos Soto"))
    }

    @Test
    fun validarMotivo_menorA5() {
        assertNotNull(ValidadorReserva.validarMotivo("Tall"))
    }

    @Test
    fun validarAsistentes_cero() {
        assertNotNull(ValidadorReserva.validarAsistentes("0"))
    }

    @Test
    fun validarAsistentes_superaCapacidad() {
        assertNotNull(ValidadorReserva.validarAsistentes("40", 30))
    }

    @Test
    fun validarAsistentes_valido() {
        assertNull(ValidadorReserva.validarAsistentes("25", 30))
    }

    @Test
    fun validarJustificacion_menorA10() {
        assertNotNull(ValidadorReserva.validarJustificacion("corto"))
    }

    @Test
    fun validarFormulario_todoValido() {
        assertNull(ValidadorReserva.validarFormulario("Taller de lectura", "3A", "10", 30))
    }

    @Test
    fun hayChoqueHorario_mismoBloque() {
        val reservas = listOf(Triple("1", "2026-11-27", "08:15"))
        assertTrue(ValidadorReserva.hayChoqueHorario("1", "2026-11-27", "08:15", reservas))
    }

    @Test
    fun hayChoqueHorario_otroEspacio() {
        val reservas = listOf(Triple("1", "2026-11-27", "08:15"))
        assertFalse(ValidadorReserva.hayChoqueHorario("2", "2026-11-27", "08:15", reservas))
    }

    // ---------- Offline: mapper de notificaciones ----------

    @Test
    fun notificacionDto_aEntity_mantieneCampos() {
        val dto = NotificacionDto(
            id = "n1",
            usuarioId = "u1",
            titulo = "Reserva aprobada",
            mensaje = "Tu reserva fue aprobada",
            tipo = "APROBADA",
            fechaEnvio = "2026-12-14T10:00:00",
            leida = false,
            reservaId = "r1"
        )
        assertEquals(dto, dto.toEntity().toDto())
    }

    @Test
    fun notificacionEntity_aDto_respetaLeida() {
        val entity = NotificacionEntity(
            id = "n2",
            usuarioId = "u1",
            titulo = "Aviso",
            mensaje = "Mensaje",
            tipo = "SISTEMA",
            leida = true
        )
        assertTrue(entity.toDto().leida)
    }

    // ---------- Offline: cola de operaciones ----------

    @Test
    fun payloadReserva_roundTripGson() {
        val request = ReservaRequestDto(
            espacioId = "1",
            espacioNombre = "Laboratorio",
            usuarioId = "u1",
            solicitanteNombre = "Profesor",
            perfilSolicitante = "DOCENTE",
            fecha = "2026-12-15",
            horaInicio = "08:15",
            horaTermino = "09:00",
            actividad = "Clase",
            cursoGrupo = "3A",
            asistentes = 10
        )
        val json = Gson().toJson(request)
        assertEquals(request, Gson().fromJson(json, ReservaRequestDto::class.java))
    }

    @Test
    fun operacionPendiente_guardaTipoYPayload() {
        val op = OperacionPendiente(
            tipo = "CREAR_RESERVA",
            payload = "{\"espacioId\":\"1\"}",
            entidadLocalId = 7L
        )
        assertEquals("CREAR_RESERVA", op.tipo)
        assertEquals(7L, op.entidadLocalId)
    }

    // ---------- Offline: mensajes ----------

    @Test
    fun mensajeOffline_sinConexion() {
        assertEquals(
            "Modo offline · mostrando datos guardados en el dispositivo",
            OfflineMensajes.deError("SIN_CONEXION", "No hay conexión con el servidor. Revisa tu internet.")
        )
    }

    @Test
    fun mensajeOffline_errorDistinto_seMantiene() {
        assertEquals("Error interno", OfflineMensajes.deError("ERROR_INTERNO", "Error interno"))
    }

    @Test
    fun archivoRemoto_aLocal_mantieneAutorFechaYEstado() {
        val dto = ArchivoRemotoDto(
            id = "a1",
            usuarioId = "u1",
            usuarioNombre = "Profesor de Aula",
            reservaId = "r1",
            nombre = "informe.pdf",
            tipo = "PDF",
            mimeType = "application/pdf",
            tamano = 1234L,
            fechaSubida = "2026-12-14T10:14:36.14"
        )
        val local = dto.toArchivoLocal()
        assertEquals("informe.pdf", local.nombre)
        assertEquals("PDF", local.tipo)
        assertEquals("Profesor de Aula", local.subidoPor)
        assertEquals("10:14 14/12/2026", local.fechaSubida)
        assertEquals("a1", local.remotoId)
        assertTrue(local.subido)
    }

    @Test
    fun archivoRemoto_sinTipo_deduceExtension() {
        val dto = ArchivoRemotoDto(id = "a2", nombre = "foto.jpg", tipo = null)
        assertEquals("IMAGEN", dto.toArchivoLocal().tipo)
    }

    @Test
    fun formatearFechaHoraIso_conMilisegundos() {
        assertEquals("10:14 14/12/2026", DateTimeUtils.formatearFechaHoraIso("2026-12-14T10:14:36.14"))
    }

    @Test
    fun formatearFechaHoraIso_sinMilisegundos() {
        assertEquals("10:55 14/12/2026", DateTimeUtils.formatearFechaHoraIso("2026-12-14T10:55:54"))
    }

    @Test
    fun formatearFechaHoraIso_invalidaONula() {
        assertEquals("—", DateTimeUtils.formatearFechaHoraIso(null))
        assertEquals("texto", DateTimeUtils.formatearFechaHoraIso("texto"))
    }

    // ---------- Password local (offline) ----------

    @Test
    fun hashLocal_noGuardaLaClaveEnClaro() {
        val hash = PasswordLocal.hash("123456")
        assertFalse(hash.contains("123456"))
        assertTrue(PasswordLocal.esHash(hash))
    }

    @Test
    fun hashLocal_verificaCorrectaEIncorrecta() {
        val hash = PasswordLocal.hash("secreta")
        assertTrue(PasswordLocal.verificar("secreta", hash))
        assertFalse(PasswordLocal.verificar("otra", hash))
    }

    @Test
    fun hashLocal_usaSaltDistinto() {
        assertFalse(PasswordLocal.hash("misma") == PasswordLocal.hash("misma"))
    }

    @Test
    fun hashLocal_compatibleConTextoPlanoAntiguo() {
        assertTrue(PasswordLocal.verificar("123456", "123456"))
        assertFalse(PasswordLocal.verificar("otra", "123456"))
    }

    @Test
    fun esOffline_sinConexion() {
        assertTrue(OfflineMensajes.esOffline("SIN_CONEXION"))
        assertTrue(OfflineMensajes.esOffline("TIEMPO_AGOTADO"))
        assertFalse(OfflineMensajes.esOffline("ERROR_INTERNO"))
    }
}
