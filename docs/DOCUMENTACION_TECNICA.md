# Documentación técnica — App Colegio Marcela Paz

## 1. Contexto
Aplicación móvil para gestionar la reserva de espacios físicos de la Escuela Escritora Marcela Paz (salas, laboratorios, biblioteca, gimnasio, patios). El personal solicita bloques horarios de 45 minutos con anticipación; Inspectoría aprueba, rechaza o bloquea horarios.

**Actores y permisos**
- **Solicitante** (`rol SOLICITANTE`, cualquier perfil): consulta el catálogo, crea y cancela sus reservas y gestiona sus propios archivos.
- **Inspector autorizado** (`perfil INSPECTORIA` + `autorizadoAdmin = true`): aprueba o rechaza solicitudes, crea bloqueos, cambia el estado de los espacios y ve todos los archivos. También puede solicitar reservas como cualquier usuario, pero no puede nombrar administradores.
- **Superadmin** (`rol ADMIN`): todo lo del inspector autorizado y, además, autoriza o revoca permisos de admin solo a usuarios con perfil `INSPECTORIA` desde **Perfil → Gestión Inspectoría**.
- El registro público siempre crea `SOLICITANTE`. El superadmin lo siembra `DataInitializer.java`.
- Los permisos se recalculan desde la base de datos en cada petición (`JwtAuthFilter`), por lo que una revocación es inmediata. Las autoridades emitidas son `ROLE_ADMIN` y `ROLE_SUPERADMIN`.

## 2. Arquitectura
```
App Android (Kotlin + Jetpack Compose)
 ├── Retrofit #1 ──HTTPS──▶ Spring Boot (Render) ──▶ PostgreSQL (Neon)
 ├── Retrofit #2 ──HTTPS──▶ API externa date.nager.at (feriados de Chile)
 └── Room v8 (SQLite local) ← espejo/offline + cola de operaciones + SharedPreferences (sesión y tema)
```

Módulos:
- `app/src/main/java/com/example/myapplication/ui/` — pantallas Compose y tema Material 3 (incluye override manual claro/oscuro desde Perfil).
- `.../viewmodel/AppViewModel.kt` — estado de la UI, sesión (`esAdmin`/`esSuperadmin`), tema, feriados, sincronización API↔Room, cola offline.
- `.../data/remote/` — `ApiService` (backend propio), `FeriadosApiService` (API externa), DTOs, mappers, `BackendRepository`, `RetrofitClient`.
- `.../data/local/` — Room v8 (`AppDatabase` y `MIGRACION_7_8`), DAOs de usuario, espacio, reserva y archivo, `PasswordLocal` (PBKDF2).
- `.../logic/ValidadorReserva.kt` — validaciones puras de formularios y reglas.
- `.../utils/DateTimeUtils.kt` — fechas, bloques de 45 min, días hábiles y feriados.
- `.../utils/NotificationHelper.kt` — canal y notificaciones locales que abren la app en la reserva.
- `backend/` — Spring Boot: controllers, `ReservaService`, `NotificacionService`, `MailService`, repositorios, entidades, seguridad JWT/Spring Security, perfiles `local` (H2) y `prod` (Neon), `Dockerfile`.
- `render.yaml` — blueprint del Web Service en Render (`rootDir: backend`, health `/api/health`).

**Modo offline**
- Room v8 mantiene espejo local de espacios, reservas, archivos y usuario.
- Las operaciones sin conexión se guardan en una cola de hasta 5 intentos y se reintentan al recuperar conexión.
- El polling de notificaciones es de 60 s y se pausa sin conexión; Catálogo, Mis Reservas y Archivos tienen pull-to-refresh.

## 3. Endpoints principales
| Método | Ruta | Uso |
|---|---|---|
| POST | `/api/auth/login` | Login (devuelve `esAdmin` y `esSuperadmin`) |
| POST | `/api/auth/register` | Registro de personal (`rol=SOLICITANTE`) |
| POST | `/api/auth/forgot-password` | Solicitar código de recuperación (respuesta genérica) |
| POST | `/api/auth/reset-password` | Cambiar contraseña con código vigente |
| GET | `/api/espacios` | Catálogo |
| POST | `/api/reservas` | Crear reserva |
| PATCH | `/api/espacios/{id}/estado` | Cambiar estado del espacio (admin) |
| GET | `/api/reservas` / `/pendientes` | Listar / solicitudes pendientes |
| PATCH | `/api/reservas/{id}/estado` | Aprobar / rechazar / cancelar |
| POST | `/api/reservas/finalizar-vencidas` | Cerrar reservas vencidas |
| GET/POST/DELETE | `/api/bloqueos` | Bloqueos horarios |
| GET/PATCH | `/api/notificaciones/...` | Notificaciones por usuario (propias; admin ve todas) |
| POST/GET/DELETE | `/api/archivos` | Subir (multipart, máx. 10 MB), listar solo metadatos, descargar (`/{id}/contenido`) y borrar con permisos por dueño |
| GET | `/api/usuarios` | Listar usuarios (solo superadmin) |
| PATCH | `/api/usuarios/{id}/autorizar-admin` | Autorizar/revocar inspector (solo superadmin, perfil `INSPECTORIA`) |
| GET | `/api/health` | Health check: siempre 200 e informa el estado de la BD en el cuerpo |

API externa: `GET https://date.nager.at/api/v3/PublicHolidays/{anio}/CL`.

## 4. Reglas de negocio
- Anticipación mínima de **1 día hábil** (zona `America/Santiago`; se omiten sábado, domingo y feriados legales de la API externa).
- Sin solapamiento con reservas `PENDIENTE`/`APROBADA` ni con bloqueos.
- Asistentes entre 1 y la capacidad del espacio.
- El espacio no puede estar `EN_MANTENIMIENTO` ni `FUERA_DE_SERVICIO`; Inspectoría puede cambiar el estado desde el panel Admin.
- Bloques horarios contiguos de 45 minutos.
- Justificación de rechazo de al menos 10 caracteres.
- Reservas nuevas se crean `PENDIENTE`; las vencidas pasan a `FINALIZADA`.
- Bloqueos horarios: se crean con espacio, fecha, rango y motivo; al aprobar una reserva se revisa que no se solape.
- Notificaciones de nuevas solicitudes se envían solo a administradores efectivos (superadmin o inspectores autorizados).
- Archivos: el administrador efectivo ve y descarga todo; cada solicitante solo ve, descarga y borra los suyos (validado en backend). Los listados usan una proyección con solo metadatos (sin `contenido`) y el binario se carga únicamente al descargar o al subir.

## 5. Seguridad
- Contraseñas con BCrypt; migración de claves antiguas al iniciar.
- Autenticación por JWT con Spring Security; en perfil `prod`, `JwtService` falla si `JWT_SECRET` falta, es corto o corresponde al valor de desarrollo.
- Recuperación de contraseña: códigos de 6 dígitos persistidos con hash, expiración de 15 minutos, límite de solicitudes e intentos y respuesta genérica exista o no el correo.
- Correo: API HTTP de Brevo asíncrona (`@Async`, `BREVO_API_KEY`) con respaldo SMTP y timeouts.
- Swagger deshabilitado en producción; errores 500 genéricos sin detalles internos.
- App: `allowBackup=false`, sin tráfico HTTP en claro (solo red local en debug) y orientación fija en vertical.

## 6. Compilación y verificación
```powershell
# Debug
.\gradlew.bat :app:assembleDebug

# Release firmado (keystore y credenciales en local.properties, ignorado por Git)
.\gradlew.bat :app:assembleRelease
& "D:\Android\Sdk\build-tools\35.0.0\apksigner.bat" verify --verbose --print-certs app\build\outputs\apk\release\app-release.apk

# Pruebas unitarias app (49 pruebas)
.\gradlew.bat :app:testDebugUnitTest

# Pruebas backend (10 pruebas: contexto, JWT, seguridad API y archivos)
cd backend
.\gradlew.bat test

# Backend local (H2)
cd backend
.\gradlew.bat bootRun
```

La URL base se inyecta desde `app/build.gradle.kts` (`BuildConfig.BASE_URL`). Por defecto apunta a Render; para un backend local con emulador: `-PBACKEND_URL=http://10.0.2.2:8080/`.

## 7. Estado EFT
| Criterio | Estado |
|---|---|
| Material 3, formularios validados, navegación, estado, almacenamiento local | ✅ |
| Microservicio Spring Boot + consumo vía Retrofit | ✅ |
| API externa (feriados Chile) | ✅ |
| Pruebas automatizadas (59: 49 app + 10 backend) | ✅ |
| APK firmado (v2.0) | ✅ |
| Documentación técnica | ✅ (este archivo) |
| Contexto definido | ✅ (sección 1) |
| Jerarquía de administradores (superadmin / inspector autorizado / solicitante) | ✅ |
| Seguridad (JWT, BCrypt, recuperación con código, Brevo) | ✅ |
| Modo offline-first (Room v8, cola y sincronización) | ✅ |
| Archivos compartidos con permisos por usuario | ✅ |
| Panel Inspectoría: bloqueos y estados | ✅ (Admin con pestañas y confirmaciones) |
| Gestión Inspectoría en Perfil (solo superadmin) | ✅ |
| Visor de archivos in-app | ✅ (imágenes, PDF, Office y texto sin `ACTION_VIEW`) |
| Perfil con estadísticas y tema | ✅ |

## 8. Defensa
1. Abrir la app: catálogo desde Render → detalle → seleccionar bloque → formulario → reserva.
2. Mostrar el panel de Inspectoría: pendientes, aprobar/rechazar con confirmación, bloqueos y cambio de estado de espacios.
3. Entrar como superadmin a **Perfil → Gestión Inspectoría** y autorizar o revocar un inspector (solo usuarios con perfil `INSPECTORIA`).
4. Subir una imagen/PDF y abrirlo con **Ver en pantalla completa** (visor dentro de la app).
5. Explicar `App → Retrofit → Spring Boot → Neon`, el espejo Room v8 (offline con cola) y la recuperación de contraseña por correo.
6. Mostrar el APK verificado con `apksigner` y las 59 pruebas (49 app + 10 backend).
7. Estar listo para modificar algo en vivo (por ejemplo un color en `ui/theme/Color.kt`).

**Antes de defender**: despertar Render con `https://app-movil-ev-2.onrender.com/api/health` (~10 min antes); el plan gratis duerme el servicio y la primera petición tarda 30-60 s (puede mostrar 502 mientras despierta).
