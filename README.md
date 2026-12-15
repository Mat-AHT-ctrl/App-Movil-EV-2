# Portal de Reserva de Espacios · Escuela Escritora Marcela Paz

App móvil Android para solicitar, validar y administrar la reserva de salas y espacios escolares, pensada para docentes e Inspectoría.

> MVP académico desarrollado para el **Hito 3 / EFT** de *DSY1105 · Desarrollo de Aplicaciones Móviles* (Duoc UC). No corresponde a un despliegue productivo definitivo.

## Equipo

| Rol | Nombre |
|---|---|
| Integrante | Matías Contreras |
| Integrante | Mateo Hormaeche |
| Asignatura | Desarrollo de Aplicaciones Móviles (DSY1105) |
| Sección | 005D |
| Profesor | Fabián Carvacho Guerrero |
| Socio formador | Escuela Escritora Marcela Paz |

## El problema

Las reservas de salas, laboratorios, biblioteca, gimnasio y patios se gestionaban de forma manual: consulta presencial, registro en planillas o cuadernos y confirmación verbal. Esto causaba topes de horario, demoras y ninguna trazabilidad.

## La solución

Una app que permite consultar espacios, reservar bloques de 45 minutos con validaciones automáticas y recibir avisos cuando Inspectoría aprueba, rechaza o bloquea un horario.

## Roles

| Rol | Quién | Qué puede hacer |
|---|---|---|
| `SOLICITANTE` | Docente, UTP, PIE, Dirección | Consultar el catálogo, crear y cancelar sus reservas, subir archivos |
| `ADMIN` | Inspectoría | Aprobar o rechazar solicitudes, crear bloqueos horarios y cambiar el estado de los espacios |

El registro desde la app siempre crea un `SOLICITANTE`. El usuario `ADMIN` lo crea el backend al iniciar (`DataInitializer.java`).

## Funcionalidades

- Catálogo de espacios con búsqueda y filtros por categoría.
- Reserva en bloques contiguos de 45 minutos, con formulario validado.
- Validación de días hábiles y feriados de Chile mediante la API pública [date.nager.at](https://date.nager.at).
- Adjuntar archivos (PDF, Word, fotos) y abrirlos en un visor dentro de la app.
- Panel de Inspectoría: solicitudes pendientes, aprobar/rechazar con justificación, bloqueos horarios y estado de los espacios.
- Notificaciones al solicitante según el resultado de su reserva.
- Modo offline: respaldo local con Room y cola de operaciones pendientes que se sincroniza al recuperar la conexión.
- Perfil con estadísticas y tema claro/oscuro.

## Reglas de negocio

- Anticipación mínima de **1 día hábil** (zona `America/Santiago`, sin sábados, domingos ni feriados legales).
- Sin solapamiento con reservas `PENDIENTE` o `APROBADA` ni con bloqueos.
- Asistentes entre 1 y la capacidad del espacio.
- No se puede reservar un espacio `EN_MANTENIMIENTO` o `FUERA_DE_SERVICIO`.
- El rechazo exige una justificación de al menos 10 caracteres.
- Las reservas nuevas nacen `PENDIENTE`. Los demás estados son `APROBADA`, `RECHAZADA` y `CANCELADA`, y las reservas vencidas pasan a `FINALIZADA`.

## Arquitectura

```
App Android (Kotlin + Jetpack Compose)
 ├── Retrofit ──HTTPS──▶ Spring Boot (Render) ──▶ PostgreSQL (Neon)
 ├── Retrofit ──HTTPS──▶ API externa date.nager.at (feriados de Chile)
 └── Room (SQLite local): espejo offline + SharedPreferences (sesión y tema)
```

| Capa | Tecnología |
|---|---|
| Interfaz | Kotlin, Jetpack Compose, Material 3 |
| Lógica | MVVM (`AppViewModel`), validaciones en `ValidadorReserva` |
| Datos | Room/SQLite (local) y Retrofit (remoto) |
| Backend | Spring Boot, API REST, autenticación con JWT |
| Base de datos | PostgreSQL en Neon (producción) y H2 (local) |
| Despliegue | Render (`render.yaml`, health check en `/api/health`) |

## Estructura del proyecto

```
.
├── app/                         # App Android
│   └── src/main/java/com/example/myapplication/
│       ├── ui/                  # Pantallas Compose y tema Material 3
│       ├── viewmodel/           # Estado de la UI y sincronización API ↔ Room
│       ├── data/local/          # Room: base de datos y DAOs
│       ├── data/remote/         # Retrofit, DTOs, mappers y repositorio
│       ├── logic/               # Validaciones y reglas
│       ├── model/               # Modelos
│       └── utils/               # Fechas, bloques de 45 min y notificaciones
├── backend/                     # Microservicio Spring Boot
│   └── src/main/java/com/marcela_paz/backend/
│       ├── controller/          # Endpoints REST
│       ├── service/             # Lógica de reservas, correo y notificaciones
│       ├── repository/          # Acceso a datos
│       ├── model/ y dto/        # Entidades y DTOs
│       └── security/ y config/  # JWT, seguridad y CORS
├── docs/                        # Documentación técnica
└── render.yaml                  # Despliegue en Render
```

## Endpoints principales

| Método | Ruta | Uso |
|---|---|---|
| POST | `/api/auth/login` | Iniciar sesión |
| POST | `/api/auth/register` | Registrar personal (`SOLICITANTE`) |
| GET | `/api/espacios` | Catálogo de espacios |
| PATCH | `/api/espacios/{id}/estado` | Cambiar estado del espacio (admin) |
| POST | `/api/reservas` | Crear reserva |
| GET | `/api/reservas` · `/api/reservas/pendientes` | Listar reservas y pendientes |
| PATCH | `/api/reservas/{id}/estado` | Aprobar, rechazar o cancelar |
| POST | `/api/reservas/finalizar-vencidas` | Cerrar reservas vencidas |
| GET · POST · DELETE | `/api/bloqueos` | Bloqueos horarios |
| GET · PATCH | `/api/notificaciones/...` | Notificaciones |
| GET | `/api/health` | Health check |

## Cómo ejecutarlo

### Requisitos

- Android Studio y JDK 17 o superior
- Un teléfono o emulador Android

### App (debug)

```powershell
.\gradlew.bat :app:assembleDebug
```

Por defecto la app apunta al backend en Render. Para usar un backend local desde el emulador:

```powershell
.\gradlew.bat :app:assembleDebug -PBACKEND_URL=http://10.0.2.2:8080/
```

### Backend local (H2)

```powershell
cd backend
.\gradlew.bat bootRun
```

Copia `application-local.properties.example` a `application-local.properties` y completa tus propios valores. **No subas ese archivo al repositorio.**

### APK firmado (release)

```powershell
.\gradlew.bat :app:assembleRelease
```

El keystore y sus credenciales se definen en `local.properties`, que está ignorado por Git.

### Pruebas unitarias

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

El proyecto incluye 30 pruebas unitarias.

## Notas importantes

- El backend está en el plan gratuito de Render y se **duerme por inactividad**. La primera petición puede tardar de 30 a 60 segundos. Para despertarlo, abre `https://app-movil-ev-2.onrender.com/api/health` unos minutos antes de usar la app.
- La app consulta al servidor cada 60 segundos para mantener los datos actualizados.
- Los datos de la demo son ficticios; el proyecto no usa datos personales reales.

## Próximos pasos

- Piloto controlado con docentes e Inspectoría.
- Notificaciones push nativas con Firebase Cloud Messaging e integración con correo institucional.
- Reportes mensuales de ocupación por sala y exportación estadística.

## Seguridad

Nunca subas al repositorio keystores (`.jks`), `local.properties`, `application-local.properties` ni archivos con credenciales. Verifica que estén en el `.gitignore`.
