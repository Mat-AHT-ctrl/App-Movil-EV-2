package com.example.myapplication.viewmodel

import android.app.Application
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.local.AppDatabase
import com.example.myapplication.data.local.DatabaseProvider
import com.example.myapplication.data.remote.ApiResult
import com.example.myapplication.data.remote.BackendRepository
import com.example.myapplication.data.remote.BloqueoDto
import com.example.myapplication.data.remote.BloqueoRequestDto
import com.example.myapplication.data.remote.EspacioDto
import com.example.myapplication.data.remote.EstadoMapper
import com.example.myapplication.data.remote.ForgotPasswordResponseDto
import com.example.myapplication.data.remote.LoginResponseDto
import com.example.myapplication.data.remote.NotificacionDto
import com.example.myapplication.data.remote.ReservaDto
import com.example.myapplication.data.remote.ReservaRequestDto
import com.example.myapplication.data.remote.SesionToken
import com.example.myapplication.data.remote.toArchivoLocal
import com.example.myapplication.data.remote.toDto
import com.example.myapplication.data.remote.toEntity
import com.example.myapplication.data.remote.UsuarioAdminDto
import com.example.myapplication.data.remote.toEspacio
import com.example.myapplication.data.remote.toReservaLocal
import com.example.myapplication.logic.PasswordLocal
import com.example.myapplication.model.ArchivoItem
import com.example.myapplication.model.Espacio
import com.example.myapplication.model.OperacionPendiente
import com.example.myapplication.model.Reserva
import com.example.myapplication.model.Usuario
import com.example.myapplication.utils.NotificationHelper
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** Resultado del login, para que la UI muestre el mensaje correcto. */
sealed interface LoginResult {
    data object Ok : LoginResult
    data object CredencialesInvalidas : LoginResult
    data class Error(val mensaje: String) : LoginResult
}

/** Reserva lista para Mis Reservas / Inspectoría (local u remota). */
data class ReservaVista(
    val idLocal: Int = 0,
    val idRemota: String? = null,
    val claveReserva: String = "",
    val espacioId: String = "",
    val espacioNombre: String,
    val usuarioId: String = "",
    val solicitanteNombre: String = "",
    val perfilSolicitante: String = "",
    val fecha: String,
    val horaInicio: String,
    val horaTermino: String,
    val actividad: String = "",
    val cursoGrupo: String = "",
    val asistentes: Int = 0,
    val estado: String,
    val justificacion: String? = null
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val database: AppDatabase by lazy {
        DatabaseProvider.getDatabase(application)
    }

    private val backend = BackendRepository()
    private val gson = Gson()

    var currentScreen by mutableStateOf("login")
    var espacioSeleccionado: Espacio? by mutableStateOf(null)

    /** Reserva que se debe abrir al llegar a Mis Reservas (desde una notificación). */
    var reservaDestino by mutableStateOf<String?>(null)
        private set

    fun abrirReserva(id: String) {
        reservaDestino = id
        // Si no hay sesión iniciada, se mantiene el login.
        if (currentScreen !in setOf("login", "register")) {
            currentScreen = "misReservas"
        }
    }

    fun consumirReservaDestino() {
        reservaDestino = null
    }

    /** Feriados legales de Chile (API externa). Vacío = solo fin de semana. */
    var feriadosChile by mutableStateOf(emptySet<String>())
        private set

    /** Selección real del detalle (fecha dd/MM/yyyy y bloques contiguos). */
    var reservaFecha by mutableStateOf("")
    var reservaHoraInicio by mutableStateOf("08:15")
    var reservaHoraTermino by mutableStateOf("09:00")

    /** Usuario tal como lo devuelve el backend (id UUID, rol y perfil reales). */
    var usuarioRemoto: LoginResponseDto? by mutableStateOf(null)
        private set

    /** Notificaciones del usuario y contador de no leídas (campana del TopAppBar). */
    var notificaciones by mutableStateOf<List<NotificacionDto>>(emptyList())
        private set
    var conteoNoLeidas by mutableStateOf(0L)
        private set

    private var idsNotificacionesConocidos: Set<String> = emptySet()
    private var notificacionesInicializadas = false

    /** true cuando se entro sin conexion, usando la copia local de Room. */
    var modoOffline by mutableStateOf(false)
        private set

    /** Tema oscuro manual (se usa cuando NO se sigue el tema del sistema). */
    var darkTheme by mutableStateOf(false)
        private set

    /** Si es true, la app sigue el tema claro/oscuro del celular. */
    var seguirTemaSistema by mutableStateOf(true)
        private set

    private val prefs: SharedPreferences by lazy {
        application.getSharedPreferences("app_colegio_prefs", android.content.Context.MODE_PRIVATE)
    }

    private var _currentUser: Usuario? = null
    val currentUser: Usuario?
        get() = _currentUser

    /** Permisos efectivos que informa el backend (se restauran de la sesión). */
    private var permisoAdmin: Boolean? = null
    private var permisoSuperadmin: Boolean? = null

    val esAdmin: Boolean
        get() = permisoAdmin ?: _currentUser?.rol.equals("admin", ignoreCase = true)

    /** Solo el superadmin puede gestionar usuarios. */
    val esSuperadmin: Boolean
        get() = permisoSuperadmin ?: _currentUser?.rol.equals("admin", ignoreCase = true)

    init {
        viewModelScope.launch {
            try {
                crearUsuariosPredeterminados()
                crearEspaciosPredeterminados()
                cargarFeriados()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        // Cargar preferencias de tema guardadas
        darkTheme = prefs.getBoolean("dark_theme", false)
        seguirTemaSistema = prefs.getBoolean("seguir_tema_sistema", true)
        // Cargar sesión persistente (no resetea al girar el teléfono)
        cargarSesion()
    }

    /** Marca todas como leídas: Room primero, backend después. */
    fun marcarTodasComoLeidas() {
        viewModelScope.launch {
            val usuarioId = usuarioRemoto?.id ?: return@launch
            database.notificacionDao().marcarTodasComoLeidas(usuarioId)
            notificaciones = notificaciones.map { it.copy(leida = true) }
            conteoNoLeidas = 0L
            backend.marcarTodasLeidas(usuarioId)
        }
    }

    /** Cambia el tema manual y deja de seguir el tema del sistema. */
    fun cambiarTema(activado: Boolean) {
        darkTheme = activado
        seguirTemaSistema = false
        prefs.edit()
            .putBoolean("dark_theme", activado)
            .putBoolean("seguir_tema_sistema", false)
            .apply()
    }

    /** Activa/desactiva seguir el tema claro/oscuro del celular. */
    fun cambiarSeguirTemaSistema(activado: Boolean) {
        seguirTemaSistema = activado
        prefs.edit().putBoolean("seguir_tema_sistema", activado).apply()
    }

    /** API externa: si falla, seguimos considerando solo sábado/domingo. */
    private suspend fun cargarFeriados() {
        when (val resultado = backend.listarFeriados(java.time.LocalDate.now().year)) {
            is ApiResult.Ok -> feriadosChile = resultado.data.map { it.date }.toSet()
            is ApiResult.Error -> Unit
        }
    }

    // ===== NOTIFICACIONES =====

    /** Carga notificaciones: primero Room, luego refresca desde el backend. */
    suspend fun cargarNotificaciones() {
        val usuarioId = usuarioRemoto?.id ?: return
        val dao = database.notificacionDao()

        // 1) Local primero: la campana funciona aunque no haya red.
        val locales = dao.getByUsuario(usuarioId).map { it.toDto() }
        notificaciones = locales
        conteoNoLeidas = locales.count { !it.leida }.toLong()

        // 2) Refresco remoto si hay conexión.
        when (val resultado = backend.listarNotificaciones(usuarioId)) {
            is ApiResult.Ok -> {
                modoOffline = false
                val datos = resultado.data
                val nuevas = if (notificacionesInicializadas) {
                    datos.filter { !it.leida && it.id !in idsNotificacionesConocidos }
                } else {
                    emptyList()
                }
                dao.deleteByUsuario(usuarioId)
                dao.insertAll(datos.map { it.toEntity() })
                notificaciones = datos
                idsNotificacionesConocidos = datos.map { it.id }.toSet()
                notificacionesInicializadas = true
                nuevas.forEach { NotificationHelper.mostrar(getApplication(), it) }
            }
            is ApiResult.Error -> {
                idsNotificacionesConocidos = locales.map { it.id }.toSet()
                notificacionesInicializadas = true
            }
        }

        when (val resultado = backend.contarNoLeidas(usuarioId)) {
            is ApiResult.Ok -> conteoNoLeidas = resultado.data
            is ApiResult.Error -> Unit // se conserva el conteo local calculado arriba
        }
    }

    /** Marca una notificación como leída: Room primero, backend después. */
    fun marcarNotificacionLeida(id: String) {
        viewModelScope.launch {
            var eraNoLeida = false
            notificaciones = notificaciones.map { notif ->
                if (notif.id == id && !notif.leida) {
                    eraNoLeida = true
                    notif.copy(leida = true)
                } else notif
            }
            if (eraNoLeida) {
                database.notificacionDao().marcarLeida(id)
                conteoNoLeidas = (conteoNoLeidas - 1).coerceAtLeast(0L)
            }
            backend.marcarLeida(id)
        }
    }

    // ===== SESIÓN PERSISTENTE =====

    /** Guarda la sesión activa en SharedPreferences. */
    private fun guardarSesion() {
        val remoto = usuarioRemoto ?: return
        val editor = prefs.edit()
        editor.putString("sesion_email", remoto.email)
        editor.putString("sesion_nombre", remoto.nombre)
        editor.putString("sesion_rol", remoto.rol)
        editor.putString("sesion_perfil", remoto.perfil)
        editor.putString("sesion_id", remoto.id)
        editor.putString("sesion_token", SesionToken.token)
        editor.putBoolean("sesion_es_admin", esAdmin)
        editor.putBoolean("sesion_es_superadmin", esSuperadmin)
        editor.putBoolean("sesion_modoffline", modoOffline)
        editor.apply()
    }

    /** Carga la sesión guardada si existe (evita reset al girar el teléfono). */
    private fun cargarSesion() {
        val email = prefs.getString("sesion_email", null) ?: return
        val nombre = prefs.getString("sesion_nombre", null) ?: return
        val rol = prefs.getString("sesion_rol", null) ?: return
        val perfil = prefs.getString("sesion_perfil", null) ?: "DOCENTE"
        val id = prefs.getString("sesion_id", null) ?: return
        val modOffline = prefs.getBoolean("sesion_modoffline", false)

        SesionToken.token = prefs.getString("sesion_token", null)
        permisoAdmin = prefs.getBoolean("sesion_es_admin", rol.equals("ADMIN", ignoreCase = true))
        permisoSuperadmin = prefs.getBoolean("sesion_es_superadmin", rol.equals("ADMIN", ignoreCase = true))
        usuarioRemoto = LoginResponseDto(
            id = id, nombre = nombre, email = email, rol = rol, perfil = perfil,
            token = SesionToken.token,
            esAdmin = permisoAdmin,
            esSuperadmin = permisoSuperadmin
        )
        // Backend guarda "ADMIN"; la app usa "admin" en minusculas.
        val rolLocal = if (rol.equals("ADMIN", ignoreCase = true)) "admin" else "profesor"
        // El usuario local debe existir en Room (FK de reservas). Si la sesión
        // se restauró de SharedPreferences, creamos su espejo con id real.
        viewModelScope.launch {
            val dao = database.usuarioDao()
            val existente = dao.getByEmail(email)
            val local = if (existente == null) {
                val nuevo = Usuario(0, nombre, email, "", rolLocal)
                nuevo.copy(id = dao.insert(nuevo).toInt())
            } else {
                val actualizado = existente.copy(nombre = nombre, rol = rolLocal)
                dao.update(actualizado)
                actualizado
            }
            _currentUser = local
            cargarNotificaciones()
        }
        modoOffline = modOffline
        if (!modoOffline) {
            currentScreen = "catalogo"
        }
    }

    /** Asegura un usuario local con id válido antes de insertar en Room. */
    private suspend fun usuarioLocalId(): Int {
        _currentUser?.id?.takeIf { it > 0 }?.let { return it }
        val remoto = usuarioRemoto ?: return 0
        val dao = database.usuarioDao()
        val existente = dao.getByEmail(remoto.email)
        if (existente != null) {
            _currentUser = existente
            return existente.id
        }
        val rolLocal = if (remoto.rol.equals("ADMIN", ignoreCase = true)) "admin" else "profesor"
        val nuevo = Usuario(0, remoto.nombre, remoto.email, "", rolLocal)
        val id = dao.insert(nuevo).toInt()
        _currentUser = nuevo.copy(id = id)
        return id
    }

    /** Limpia la sesión persistente. */
    private fun limpiarSesion() {
        val editor = prefs.edit()
        editor.remove("sesion_email")
        editor.remove("sesion_nombre")
        editor.remove("sesion_rol")
        editor.remove("sesion_perfil")
        editor.remove("sesion_id")
        editor.remove("sesion_token")
        editor.remove("sesion_es_admin")
        editor.remove("sesion_es_superadmin")
        editor.remove("sesion_modoffline")
        editor.apply()
    }

    /**
     * Login contra el backend Spring Boot.
     *
     * Si no hay red (o Render esta dormido), cae a la copia local de Room:
     * la app sigue siendo usable sin conexion (offline-first).
     * Si el backend responde "credenciales invalidas", NO se cae a local,
     * para que el error sea el real.
     */
    suspend fun login(email: String, password: String): LoginResult {
        val correo = email.trim()

        return when (val respuesta = backend.login(correo, password)) {
            is ApiResult.Ok -> {
                val remoto = respuesta.data
                usuarioRemoto = remoto
                SesionToken.token = remoto.token
                permisoAdmin = remoto.esAdmin ?: remoto.rol.equals("ADMIN", ignoreCase = true)
                permisoSuperadmin = remoto.esSuperadmin ?: remoto.rol.equals("ADMIN", ignoreCase = true)
                modoOffline = false

                // Espejo local: el resto de la app sigue leyendo de Room
                val rolLocal = if (remoto.rol == "ADMIN") "admin" else "profesor"
                val existente = database.usuarioDao().getByEmail(remoto.email)
                val hashLocal = PasswordLocal.hash(password)
                val local = if (existente == null) {
                    val nuevo = Usuario(0, remoto.nombre, remoto.email, hashLocal, rolLocal)
                    val id = database.usuarioDao().insert(nuevo)
                    nuevo.copy(id = id.toInt())
                } else {
                    val actualizado = existente.copy(
                        nombre = remoto.nombre,
                        password = hashLocal,
                        rol = rolLocal
                    )
                    database.usuarioDao().update(actualizado)
                    actualizado
                }
                _currentUser = local
                guardarSesion()
                cargarNotificaciones()
                LoginResult.Ok
            }

            is ApiResult.Error -> {
                if (respuesta.codigo == "CREDENCIALES_INVALIDAS") {
                    LoginResult.CredencialesInvalidas
                } else {
                    val usuario = database.usuarioDao().getByEmail(correo)
                    if (usuario != null && PasswordLocal.verificar(password, usuario.password)) {
                        // Migra contraseñas viejas en claro al primer login offline.
                        val local = if (PasswordLocal.esHash(usuario.password)) {
                            usuario
                        } else {
                            usuario.copy(password = PasswordLocal.hash(password))
                                .also { database.usuarioDao().update(it) }
                        }
                        _currentUser = local
                        usuarioRemoto = null
                        modoOffline = true
                        LoginResult.Ok
                    } else {
                        LoginResult.Error(respuesta.mensaje)
                    }
                }
            }
        }
    }

    /**
     * Registro de personal vía backend. El rol SIEMPRE es SOLICITANTE;
     * el único ADMIN es el superusuario del backend (colegio.marcela.paz14@gmail.com).
     * Nadie puede autoasignarse ADMIN desde la app.
     */
    suspend fun register(
        nombre: String,
        email: String,
        password: String,
        perfil: String
    ): ApiResult<LoginResponseDto> {
        return backend.registrar(
            nombre = nombre.trim(),
            email = email.trim().lowercase(),
            password = password,
            perfil = perfil
        )
    }

    // ===== RECUPERACIÓN / CAMBIO DE CONTRASEÑA =====

    suspend fun solicitarResetPassword(email: String): ApiResult<ForgotPasswordResponseDto> =
        backend.solicitarResetPassword(email.trim())

    suspend fun confirmarResetPassword(
        email: String,
        codigo: String,
        nuevaPassword: String
    ): ApiResult<Unit> {
        val resultado = backend.confirmarResetPassword(email.trim(), codigo, nuevaPassword)
        if (resultado is ApiResult.Ok) actualizarPasswordLocal(email, nuevaPassword)
        return resultado
    }

    suspend fun cambiarPassword(
        email: String,
        passwordActual: String,
        nuevaPassword: String
    ): ApiResult<Unit> {
        val resultado = backend.cambiarPassword(email.trim(), passwordActual, nuevaPassword)
        if (resultado is ApiResult.Ok) actualizarPasswordLocal(email, nuevaPassword)
        return resultado
    }

    /** Mantiene el espejo de Room sincronizado con el backend tras un cambio. */
    private suspend fun actualizarPasswordLocal(email: String, nuevaPassword: String) {
        val dao = database.usuarioDao()
        val usuario = dao.getByEmail(email.trim().lowercase()) ?: return
        val actualizado = usuario.copy(password = PasswordLocal.hash(nuevaPassword))
        dao.update(actualizado)
        if (_currentUser?.email.equals(usuario.email, ignoreCase = true)) {
            _currentUser = actualizado
        }
    }

    fun logout() {
        limpiarSesion()
        SesionToken.token = null
        permisoAdmin = null
        permisoSuperadmin = null
        _currentUser = null
        usuarioRemoto = null
        modoOffline = false
        notificaciones = emptyList()
        conteoNoLeidas = 0L
        idsNotificacionesConocidos = emptySet()
        notificacionesInicializadas = false
        currentScreen = "login"
        espacioSeleccionado = null
    }

    suspend fun insertEspacio(espacio: Espacio): Long {
        return database.espacioDao().insert(espacio)
    }

    suspend fun getAllEspacios(): List<Espacio> {
        val lista = database.espacioDao().getAll()
        if (lista.isEmpty()) {
            crearEspaciosPredeterminados()
            return database.espacioDao().getAll()
        }
        return lista
    }

    /**
     * Trae los espacios reales del backend (Render + Neon).
     * Si falla la red, devuelve Error para que la UI pueda decidir qué mostrar.
     */
    suspend fun listarEspaciosBackend(): ApiResult<List<Espacio>> =
        try {
            val resultado = backend.listarEspacios()
            when (resultado) {
                is ApiResult.Ok -> ApiResult.Ok(resultado.data.map { dto -> dto.toEspacio() })
                is ApiResult.Error -> resultado
            }
        } catch (e: Exception) {
            ApiResult.Error("ERROR_DESCONOCIDO", e.message ?: "Error al cargar espacios")
        }

    /**
     * Crea una reserva en el backend (Render + Neon).
     */
    suspend fun crearReservaBackend(
        espacioId: String,
        espacioNombre: String,
        usuarioId: String,
        solicitanteNombre: String,
        perfilSolicitante: String,
        fecha: String,
        horaInicio: String,
        horaTermino: String,
        actividad: String,
        cursoGrupo: String,
        asistentes: Int,
        observaciones: String? = null,
        reservaKey: String = ""
    ): ApiResult<ReservaDto> {
        val request = ReservaRequestDto(
            espacioId = espacioId,
            espacioNombre = espacioNombre,
            usuarioId = usuarioId,
            solicitanteNombre = solicitanteNombre,
            perfilSolicitante = perfilSolicitante,
            fecha = fecha,
            horaInicio = horaInicio,
            horaTermino = horaTermino,
            actividad = actividad,
            cursoGrupo = cursoGrupo,
            asistentes = asistentes,
            observaciones = observaciones
        )
        val resultado = backend.crearReserva(request)
        if (resultado is ApiResult.Ok) {
            guardarReservaLocal(resultado.data)
        } else {
            // Sin red: queda en Room y se reenvía cuando vuelva la conexión.
            val localId = database.reservaDao().insert(
                Reserva(
                    claveReserva = reservaKey,
                    espacioId = espacioId,
                    espacioNombre = espacioNombre,
                    usuarioId = usuarioLocalId(),
                    solicitanteNombre = solicitanteNombre,
                    perfilSolicitante = perfilSolicitante,
                    fecha = fecha,
                    horaInicio = horaInicio,
                    horaTermino = horaTermino,
                    actividad = actividad,
                    cursoGrupo = cursoGrupo,
                    asistentes = asistentes,
                    observaciones = observaciones,
                    estado = "Pendiente"
                )
            )
            encolar("CREAR_RESERVA", request, localId)
        }
        return resultado
    }

    /** Cambia el estado de un espacio en el backend y en el espejo local. */
    suspend fun cambiarEstadoEspacio(espacio: Espacio, estadoBackend: String): ApiResult<EspacioDto> {
        val resultado = backend.cambiarEstadoEspacio(espacio.id, estadoBackend)
        if (resultado is ApiResult.Ok) {
            database.espacioDao().update(
                espacio.copy(estado = EstadoMapper.espacioDesdeBackend(estadoBackend))
            )
        } else {
            encolar(
                "CAMBIAR_ESTADO_ESPACIO",
                mapOf("espacioId" to espacio.id, "estado" to estadoBackend)
            )
        }
        return resultado
    }

    // ===== GESTIÓN DE USUARIOS (solo superadmin) =====

    suspend fun listarUsuarios(): ApiResult<List<UsuarioAdminDto>> = backend.listarUsuarios()

    suspend fun autorizarAdmin(id: String, autorizado: Boolean): ApiResult<UsuarioAdminDto> =
        backend.autorizarAdmin(id, autorizado)

    // ===== COLA OFFLINE =====

    private suspend fun encolar(tipo: String, payload: Any, entidadLocalId: Long? = null) {
        database.operacionDao().insertar(
            OperacionPendiente(
                tipo = tipo,
                payload = gson.toJson(payload),
                entidadLocalId = entidadLocalId
            )
        )
    }

    suspend fun operacionesPendientes(): Int = database.operacionDao().contar()

    /** Reenvía al backend las operaciones creadas sin conexión. */
    @Suppress("UNCHECKED_CAST")
    suspend fun sincronizarPendientes() {
        for (op in database.operacionDao().todas()) {
            val ok = when (op.tipo) {
                "CREAR_RESERVA" -> {
                    val request = gson.fromJson(op.payload, ReservaRequestDto::class.java)
                    when (val r = backend.crearReserva(request)) {
                        is ApiResult.Ok -> {
                            guardarReservaLocal(r.data)
                            true
                        }
                        is ApiResult.Error -> false
                    }
                }
                "APROBAR" -> {
                    val datos = gson.fromJson(op.payload, Map::class.java) as Map<String, String>
                    when (val r = backend.aprobar(datos["id"] ?: "", datos["resueltoPor"] ?: "")) {
                        is ApiResult.Ok -> {
                            guardarReservaLocal(r.data)
                            true
                        }
                        is ApiResult.Error -> false
                    }
                }
                "RECHAZAR" -> {
                    val datos = gson.fromJson(op.payload, Map::class.java) as Map<String, String>
                    when (val r = backend.rechazar(
                        datos["id"] ?: "",
                        datos["justificacion"] ?: "",
                        datos["resueltoPor"] ?: ""
                    )) {
                        is ApiResult.Ok -> {
                            guardarReservaLocal(r.data)
                            true
                        }
                        is ApiResult.Error -> false
                    }
                }
                "CANCELAR" -> {
                    val datos = gson.fromJson(op.payload, Map::class.java) as Map<String, String>
                    when (val r = backend.cancelar(
                        datos["id"] ?: "",
                        datos["justificacion"] ?: "",
                        datos["resueltoPor"] ?: ""
                    )) {
                        is ApiResult.Ok -> {
                            guardarReservaLocal(r.data)
                            true
                        }
                        is ApiResult.Error -> false
                    }
                }
                "CREAR_BLOQUEO" -> {
                    val request = gson.fromJson(op.payload, BloqueoRequestDto::class.java)
                    backend.crearBloqueo(request) is ApiResult.Ok
                }
                "ELIMINAR_BLOQUEO" -> {
                    val id = gson.fromJson(op.payload, String::class.java)
                    backend.eliminarBloqueo(id) is ApiResult.Ok
                }
                "CAMBIAR_ESTADO_ESPACIO" -> {
                    val datos = gson.fromJson(op.payload, Map::class.java) as Map<String, String>
                    backend.cambiarEstadoEspacio(
                        datos["espacioId"] ?: "",
                        datos["estado"] ?: ""
                    ) is ApiResult.Ok
                }
                else -> true // operación desconocida: se descarta
            }
            if (ok) {
                database.operacionDao().borrar(op.id)
            } else {
                // Tras varios fallos (error de negocio o red caida) se descarta
                // para que la cola no crezca ni reintente para siempre.
                database.operacionDao().incrementarIntentos(op.id)
                if (op.intentos + 1 >= MAX_INTENTOS_COLA) {
                    database.operacionDao().borrar(op.id)
                }
            }
        }
    }

    private companion object {
        const val MAX_INTENTOS_COLA = 5
    }

    // ===== SINCRONIZACION API <-> ROOM =====

    private fun ReservaDto.aVista() = ReservaVista(
        idRemota = id,
        claveReserva = id,
        espacioId = espacioId,
        espacioNombre = espacioNombre,
        usuarioId = usuarioId,
        solicitanteNombre = solicitanteNombre,
        perfilSolicitante = perfilSolicitante,
        fecha = fecha,
        horaInicio = horaInicio,
        horaTermino = horaTermino,
        actividad = actividad,
        cursoGrupo = cursoGrupo,
        asistentes = asistentes,
        estado = EstadoMapper.reservaDesdeBackend(estado),
        justificacion = justificacionRechazo ?: justificacionCancelacion
    )

    private fun Reserva.aVista() = ReservaVista(
        idLocal = id,
        claveReserva = claveReserva,
        espacioId = espacioId,
        espacioNombre = espacioNombre,
        usuarioId = usuarioId.toString(),
        solicitanteNombre = solicitanteNombre,
        perfilSolicitante = perfilSolicitante,
        fecha = fecha,
        horaInicio = horaInicio,
        horaTermino = horaTermino,
        actividad = actividad,
        cursoGrupo = cursoGrupo,
        asistentes = asistentes,
        estado = estado,
        justificacion = justificacionRechazo
    )

    private suspend fun guardarReservaLocal(dto: ReservaDto) {
        val usuarioIdLocal = usuarioLocalId()
        if (usuarioIdLocal == 0) return
        val dao = database.reservaDao()
        val existente = dao.findEquivalente(
            espacioId = dto.espacioId,
            fecha = dto.fecha,
            horaInicio = dto.horaInicio,
            horaTermino = dto.horaTermino,
            usuarioId = usuarioIdLocal
        )
        val copia = dto.toReservaLocal(usuarioIdLocal)
        if (existente == null) dao.insert(copia) else dao.update(copia.copy(id = existente.id))
    }

    /** Mis Reservas: API primero, Room como cache/offline. */
    suspend fun sincronizarMisReservas(): List<ReservaVista> {
        val remotas = when (val r = backend.listarReservas()) {
            is ApiResult.Ok -> r.data
            is ApiResult.Error -> emptyList()
        }
        val mias = if (usuarioRemoto != null) {
            remotas.filter { it.usuarioId == usuarioRemoto?.id }
        } else remotas
        mias.forEach { guardarReservaLocal(it) }

        val usuarioIdLocal = usuarioLocalId()
        val locales = if (usuarioIdLocal > 0) {
            database.reservaDao().getByUsuario(usuarioIdLocal)
        } else emptyList()
        return if (locales.isNotEmpty()) locales.map { it.aVista() } else mias.map { it.aVista() }
    }

    private fun ordenarHistorial(lista: List<ReservaVista>): List<ReservaVista> =
        lista.sortedWith(
            compareByDescending<ReservaVista> { it.fecha }
                .thenByDescending { it.horaInicio }
        )

    /** Historial completo: admin ve todas; usuario solo las suyas (cualquier estado). */
    suspend fun obtenerHistorialReservas(): List<ReservaVista> {
        val remotas = when (val r = backend.listarReservas()) {
            is ApiResult.Ok -> r.data
            is ApiResult.Error -> emptyList()
        }

        if (esAdmin) {
            val historial = if (remotas.isEmpty()) {
                database.reservaDao().getAll().map { it.aVista() }
            } else {
                remotas.map { it.aVista() }
            }
            return ordenarHistorial(historial)
        }

        val mias = if (usuarioRemoto != null) {
            remotas.filter { it.usuarioId == usuarioRemoto?.id }
        } else remotas
        mias.forEach { guardarReservaLocal(it) }

        val usuarioIdLocal = usuarioLocalId()
        val locales = if (usuarioIdLocal > 0) {
            database.reservaDao().getByUsuario(usuarioIdLocal)
        } else emptyList()
        val historial = if (locales.isNotEmpty()) locales.map { it.aVista() } else mias.map { it.aVista() }
        return ordenarHistorial(historial)
    }

    /** Panel Inspectoría: pendientes del backend con fallback local. */
    suspend fun listarPendientesParaAdmin(): ApiResult<List<ReservaVista>> =
        when (val r = backend.listarPendientes()) {
            is ApiResult.Ok -> ApiResult.Ok(r.data.map { it.aVista() })
            is ApiResult.Error -> ApiResult.Ok(database.reservaDao().getPendientes().map { it.aVista() })
        }

    suspend fun aprobarReservaRemota(idRemota: String): ApiResult<ReservaDto> {
        val resueltoPor = usuarioRemoto?.id ?: _currentUser?.id.toString()
        val resultado = backend.aprobar(idRemota, resueltoPor)
        if (resultado is ApiResult.Error) {
            encolar("APROBAR", mapOf("id" to idRemota, "resueltoPor" to resueltoPor))
        }
        return resultado
    }

    suspend fun rechazarReservaRemota(idRemota: String, justificacion: String): ApiResult<ReservaDto> {
        val resueltoPor = usuarioRemoto?.id ?: _currentUser?.id.toString()
        val resultado = backend.rechazar(idRemota, justificacion, resueltoPor)
        if (resultado is ApiResult.Error) {
            encolar(
                "RECHAZAR",
                mapOf("id" to idRemota, "justificacion" to justificacion, "resueltoPor" to resueltoPor)
            )
        }
        return resultado
    }

    suspend fun cancelarReservaRemota(idRemota: String): ApiResult<ReservaDto> {
        val resueltoPor = usuarioRemoto?.id ?: _currentUser?.id.toString()
        val resultado = backend.cancelar(idRemota, "Cancelada por el solicitante", resueltoPor)
        if (resultado is ApiResult.Ok) {
            guardarReservaLocal(resultado.data)
        } else {
            encolar(
                "CANCELAR",
                mapOf(
                    "id" to idRemota,
                    "justificacion" to "Cancelada por el solicitante",
                    "resueltoPor" to resueltoPor
                )
            )
        }
        return resultado
    }

    // ===== BLOQUEOS (Inspectoría) =====

    suspend fun listarBloqueos(): ApiResult<List<BloqueoDto>> = backend.listarBloqueos()

    suspend fun crearBloqueo(request: BloqueoRequestDto): ApiResult<BloqueoDto> {
        val resultado = backend.crearBloqueo(request)
        if (resultado is ApiResult.Error) encolar("CREAR_BLOQUEO", request)
        return resultado
    }

    suspend fun eliminarBloqueo(id: String): ApiResult<Unit> {
        val resultado = backend.eliminarBloqueo(id)
        if (resultado is ApiResult.Error) encolar("ELIMINAR_BLOQUEO", id)
        return resultado
    }

    /**
     * Devuelve los tipos de espacio únicos disponibles para los filtros del catálogo.
     */
    suspend fun obtenerTiposEspacio(): List<String> {
        val espacios = getAllEspacios()
        return listOf("Todos") + espacios.map { it.tipo }.distinct().sorted()
    }

    suspend fun crearEspaciosPredeterminados() {
        val existentes = database.espacioDao().getAll()
        if (existentes.isNotEmpty()) return

        val espacios = listOf(
            Espacio("1", "Laboratorio de Computación", "Laboratorio", "Equipado con 30 PCs, proyector y red de alta velocidad.", "Pabellón A, Piso 2", 30, "08:00 - 18:00", "Disponible"),
            Espacio("2", "Gimnasio Techado", "Deporte", "Cancha multideporte para básquetbol, vóleibol y eventos escolares.", "Pabellón B, Piso 1", 100, "08:00 - 18:00", "Disponible"),
            Espacio("3", "Sala Audiovisual", "Multimedia", "Butacas cómodas, pantalla gigante y sistema de sonido surround.", "Pabellón C, Piso 2", 50, "08:00 - 17:00", "Disponible"),
            Espacio("4", "Biblioteca Central", "Estudio", "Espacio silencioso para estudio y lectura grupal o individual.", "Pabellón A, Piso 1", 60, "08:30 - 17:00", "Disponible")
        )
        for (espacio in espacios) {
            insertEspacio(espacio)
        }
    }

    suspend fun insertReserva(reserva: Reserva): Long {
        return database.reservaDao().insert(reserva)
    }

    suspend fun getReservasByUsuario(usuarioId: Int): List<Reserva> {
        return database.reservaDao().getByUsuario(usuarioId)
    }

    suspend fun getReservasByEspacioYFecha(espacioId: String, fecha: String): List<Reserva> {
        return database.reservaDao().getByEspacioYFecha(espacioId, fecha)
    }

    suspend fun getTodasLasReservas(): List<Reserva> {
        return database.reservaDao().getAll()
    }

    suspend fun getReservasPendientes(): List<Reserva> {
        return database.reservaDao().getPendientes()
    }

    suspend fun aprobarReserva(id: Int) {
        database.reservaDao().actualizarEstado(id, "Aprobada", null)
    }

    suspend fun rechazarReserva(id: Int, justificacion: String) {
        database.reservaDao().actualizarEstado(id, "Rechazada", justificacion)
    }

    suspend fun cancelarReserva(id: Int) {
        database.reservaDao().cancelar(id)
    }

    val archivosFlow = database.archivoDao().getAllFlow()

    fun subidorActual(): String =
        usuarioRemoto?.nombre ?: _currentUser?.nombre ?: "Usuario del colegio"

    fun usuarioActualId(): String =
        usuarioRemoto?.id ?: _currentUser?.id?.toString() ?: ""

    private fun fechaHoraActual(): String =
        LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))

    fun insertArchivo(archivo: ArchivoItem) {
        viewModelScope.launch {
            database.archivoDao().insert(
                archivo.copy(
                    subidoPor = archivo.subidoPor.ifBlank { subidorActual() },
                    usuarioId = archivo.usuarioId.ifBlank { usuarioActualId() },
                    fechaSubida = archivo.fechaSubida.ifBlank { fechaHoraActual() }
                )
            )
            // Si hay red se sube al backend; si no, queda pendiente en Room.
            subirArchivosPendientes()
        }
    }

    suspend fun guardarArchivosParaReserva(reservaId: String, archivos: List<ArchivoItem>) {
        val autor = subidorActual()
        val uid = usuarioActualId()
        val fecha = fechaHoraActual()
        archivos.forEach { archivo ->
            database.archivoDao().insert(
                archivo.copy(
                    reservaId = reservaId,
                    subidoPor = autor,
                    usuarioId = uid,
                    fechaSubida = archivo.fechaSubida.ifBlank { fecha }
                )
            )
        }
    }

    suspend fun getArchivosByReserva(reservaId: String): List<ArchivoItem> =
        database.archivoDao().getByReserva(reservaId)

    fun archivosPorReservaFlow(reservaId: String): Flow<List<ArchivoItem>> =
        database.archivoDao().getByReservaFlow(reservaId)

    suspend fun getAllArchivos(): List<ArchivoItem> {
        return database.archivoDao().getAll()
    }

    private val subidaMutex = kotlinx.coroutines.sync.Mutex()

    /** Sube al backend los archivos locales que aún no tienen copia remota. */
    suspend fun subirArchivosPendientes(): Int = subidaMutex.withLock {
        val dao = database.archivoDao()
        val ctx = getApplication<Application>()
        var subidos = 0

        val actual = usuarioActualId()
        // Solo se suben los archivos del usuario con la sesión activa.
        for (archivo in dao.getNoSubidos().filter { it.usuarioId.isBlank() || it.usuarioId == actual }) {
            val uri = archivo.uri?.let { android.net.Uri.parse(it) } ?: continue
            val bytes = try {
                ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (_: Exception) {
                null
            }
            if (bytes == null || bytes.isEmpty()) continue

            val mime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
            val parte = MultipartBody.Part.createFormData(
                "file",
                archivo.nombre,
                bytes.toRequestBody(mime.toMediaTypeOrNull())
            )
            when (val resultado = backend.subirArchivo(
                parte = parte,
                usuarioId = archivo.usuarioId.ifBlank { usuarioActualId() },
                usuarioNombre = archivo.subidoPor.ifBlank { subidorActual() },
                reservaId = archivo.reservaId,
                tipo = archivo.tipo
            )) {
                is ApiResult.Ok -> {
                    dao.update(archivo.copy(remotoId = resultado.data.id, subido = true))
                    subidos++
                }
                is ApiResult.Error -> Unit // se reintenta en la próxima sincronización
            }
        }
        subidos
    }

    /**
     * Trae archivos del backend: el admin ve todos; cada usuario, solo los suyos.
     * Así, tras reinstalar, cada uno recupera lo que le corresponde.
     */
    suspend fun sincronizarArchivosRemotos() {
        val usuarioId = usuarioRemoto?.id
        val resultado = if (esAdmin) {
            backend.listarArchivosRemotos()
        } else if (usuarioId != null) {
            backend.listarArchivosPorUsuario(usuarioId)
        } else {
            return
        }

        when (resultado) {
            is ApiResult.Ok -> {
                modoOffline = false
                val dao = database.archivoDao()
                resultado.data.forEach { remoto ->
                    if (dao.getByRemotoId(remoto.id) == null) {
                        dao.insert(remoto.toArchivoLocal())
                    }
                }
            }
            is ApiResult.Error -> Unit
        }
    }

    /** Descarga el contenido remoto y lo deja disponible para el visor interno. */
    suspend fun descargarArchivo(archivo: ArchivoItem): ArchivoItem? {
        if (!archivo.uri.isNullOrBlank()) return archivo
        if (archivo.remotoId.isBlank()) return null

        return when (val resultado = backend.descargarArchivo(archivo.remotoId)) {
            is ApiResult.Ok -> {
                val ctx = getApplication<Application>()
                val extension = archivo.nombre.substringAfterLast('.', "")
                val nombreLocal = "desc_${archivo.id}" +
                    if (extension.isBlank()) "" else ".$extension"
                val destino = java.io.File(ctx.filesDir, nombreLocal)
                try {
                    resultado.data.byteStream().use { entrada ->
                        destino.outputStream().use { salida -> entrada.copyTo(salida) }
                    }
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        ctx,
                        "${ctx.packageName}.fileprovider",
                        destino
                    )
                    val actualizado = archivo.copy(uri = uri.toString())
                    database.archivoDao().update(actualizado)
                    actualizado
                } catch (_: Exception) {
                    null
                }
            }
            is ApiResult.Error -> null
        }
    }

    suspend fun deleteArchivo(id: String) {
        database.archivoDao().delete(id)
    }

    suspend fun eliminarArchivoRemoto(remotoId: String): ApiResult<Unit> =
        backend.eliminarArchivoRemoto(remotoId)

    suspend fun crearUsuariosPredeterminados() {
        // Espejo local de las dos cuentas reales del backend, para que el
        // login funcione aunque no haya señal. Se conserva la contraseña ya
        // guardada si el usuario la cambió; solo se rellena si está vacía.
        // Las claves se guardan hasheadas (PBKDF2), nunca en claro.
        val cuentas = listOf(
            Usuario(0, "Inspectoria General", "colegio.marcela.paz14@gmail.com", PasswordLocal.hash("Marcelapaz1"), "admin"),
            Usuario(0, "Profesor de Aula", "docente@colegio.cl", PasswordLocal.hash("123456"), "profesor")
        )
        val dao = database.usuarioDao()
        for (cuenta in cuentas) {
            val existente = dao.getByEmail(cuenta.email)
            if (existente == null) {
                dao.insert(cuenta)
            } else {
                // Si la clave local era texto plano, se migra a hash sin cambiarla.
                val hash = if (PasswordLocal.esHash(existente.password)) {
                    existente.password
                } else {
                    PasswordLocal.hash(existente.password.ifBlank { "123456" })
                }
                dao.update(
                    existente.copy(
                        nombre = cuenta.nombre,
                        rol = cuenta.rol,
                        password = hash
                    )
                )
            }
        }
    }
}
