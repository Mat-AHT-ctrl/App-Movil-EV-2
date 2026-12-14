package com.marcela_paz.backend.controller;

import com.marcela_paz.backend.dto.ChangePasswordRequest;
import com.marcela_paz.backend.dto.ErrorResponse;
import com.marcela_paz.backend.dto.ForgotPasswordRequest;
import com.marcela_paz.backend.dto.LoginRequest;
import com.marcela_paz.backend.dto.RegisterRequest;
import com.marcela_paz.backend.dto.ResetPasswordRequest;
import com.marcela_paz.backend.model.Usuario;
import com.marcela_paz.backend.repository.UsuarioRepository;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private com.marcela_paz.backend.security.JwtService jwtService;

    @Autowired
    private com.marcela_paz.backend.service.MailService mailService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final SecureRandom random = new SecureRandom();

    /** true = devuelve el código en la respuesta (solo demo/local). */
    @org.springframework.beans.factory.annotation.Value("${app.reset.demo:true}")
    private boolean resetDemo;

    private static final int MAX_SOLICITUDES = 5;
    private static final int MAX_INTENTOS_CODIGO = 5;
    private static final Duration VENTANA = Duration.ofMinutes(15);

    @Autowired
    private com.marcela_paz.backend.repository.CodigoRecuperacionRepository codigoRepository;

    private final ConcurrentHashMap<String, Limite> solicitudes = new ConcurrentHashMap<>();

    private record Limite(int cuenta, Instant inicio) { }

    /** Devuelve true si el email superó las solicitudes permitidas en la ventana. */
    private boolean excedeSolicitudes(String email) {
        Limite actual = solicitudes.compute(email, (k, v) -> {
            Instant ahora = Instant.now();
            if (v == null || ahora.isAfter(v.inicio().plus(VENTANA))) {
                return new Limite(1, ahora);
            }
            return new Limite(v.cuenta() + 1, v.inicio());
        });
        return actual.cuenta() > MAX_SOLICITUDES;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        Usuario usuario = usuarioRepository.findByEmail(normalizar(request.getEmail()))
            .orElseThrow(() -> new IllegalArgumentException("CREDENCIALES_INVALIDAS"));

        if (!coincidePassword(request.getPassword(), usuario.getPassword())) {
            throw new IllegalArgumentException("CREDENCIALES_INVALIDAS");
        }

        Map<String, Object> datos = datosUsuario(usuario);
        datos.put("token", jwtService.generar(usuario));
        return ResponseEntity.ok(datos);
    }

    /** Solo acepta contraseñas guardadas con BCrypt (DataInitializer migra las antiguas). */
    private boolean coincidePassword(String enviada, String guardada) {
        if (enviada == null || guardada == null) return false;
        return guardada.startsWith("$2") && passwordEncoder.matches(enviada, guardada);
    }

    /**
     * Registro de personal. El rol SIEMPRE es SOLICITANTE: nadie puede
     * autoasignarse ADMIN desde la app. El perfil no cambia el rol.
     */
    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        String email = normalizar(request.getEmail());

        if (usuarioRepository.findByEmail(email).isPresent()) {
            throw new IllegalArgumentException("EMAIL_YA_EXISTE");
        }

        Usuario.Perfil perfil;
        try {
            perfil = Usuario.Perfil.valueOf(request.getPerfil().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("PERFIL_NO_VALIDO");
        }

        Usuario usuario = usuarioRepository.save(Usuario.builder()
            .nombre(request.getNombre().trim())
            .email(email)
            .password(passwordEncoder.encode(request.getPassword()))
            .rol(Usuario.Rol.SOLICITANTE)
            .perfil(perfil)
            .build());

        return ResponseEntity.ok(datosUsuario(usuario));
    }

    /**
     * Paso 1: genera un código de 6 dígitos vigente 15 minutos.
     * Responde siempre lo mismo para no revelar si el correo existe.
     */
    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@RequestBody ForgotPasswordRequest request) {
        String email = normalizar(request.email());

        if (email.isEmpty()) {
            return respuestaGenericaReset();
        }
        if (excedeSolicitudes(email)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(new ErrorResponse(
                    "DEMASIADOS_INTENTOS",
                    "Demasiados intentos. Intenta nuevamente en 15 minutos."
                ));
        }

        Map<String, Object> respuesta = new HashMap<>();
        respuesta.put("mensaje", "Si el correo existe, recibirás un código de recuperación.");

        if (usuarioRepository.findByEmail(email).isPresent()) {
            String codigo = String.valueOf(100000 + random.nextInt(900000));
            codigoRepository.deleteByEmail(email);
            codigoRepository.save(com.marcela_paz.backend.model.CodigoRecuperacion.builder()
                .email(email)
                .codigoHash(passwordEncoder.encode(codigo))
                .expira(java.time.LocalDateTime.now().plus(VENTANA))
                .usado(false)
                .build());

            if (mailService.configurado()) {
                // Envío en segundo plano: la respuesta no espera al SMTP.
                mailService.enviarCodigo(email, codigo);
            } else if (resetDemo) {
                // Sin SMTP configurado: solo en modo demo se muestra el código.
                respuesta.put("codigoDemo", codigo);
            }
        }
        return ResponseEntity.ok(respuesta);
    }

    private ResponseEntity<?> respuestaGenericaReset() {
        Map<String, Object> respuesta = new HashMap<>();
        respuesta.put("mensaje", "Si el correo existe, recibirás un código de recuperación.");
        return ResponseEntity.ok(respuesta);
    }

    /** Paso 2: valida el código y guarda la nueva contraseña con BCrypt. */
    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody ResetPasswordRequest request) {
        String email = normalizar(request.email());

        if (request.nuevaPassword() == null || request.nuevaPassword().length() < 6) {
            return ResponseEntity.badRequest()
                .body(new ErrorResponse(
                    "PASSWORD_NO_VALIDA",
                    "La nueva contraseña debe tener al menos 6 caracteres."
                ));
        }

        com.marcela_paz.backend.model.CodigoRecuperacion vigente =
            codigoRepository.findFirstByEmailAndUsadoFalseOrderByIdDesc(email).orElse(null);

        boolean valido = vigente != null && request.codigo() != null &&
            !java.time.LocalDateTime.now().isAfter(vigente.getExpira()) &&
            passwordEncoder.matches(request.codigo(), vigente.getCodigoHash());

        if (!valido) {
            if (vigente != null) {
                vigente.setUsado(true);
                codigoRepository.save(vigente);
            }
            return ResponseEntity.badRequest()
                .body(new ErrorResponse(
                    "CODIGO_INVALIDO",
                    "El código es incorrecto o ha expirado."
                ));
        }

        Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse(
                    "USUARIO_NO_ENCONTRADO",
                    "No existe una cuenta con ese correo."
                ));
        }

        usuario.setPassword(passwordEncoder.encode(request.nuevaPassword()));
        usuarioRepository.save(usuario);
        vigente.setUsado(true);
        codigoRepository.save(vigente);

        Map<String, Object> respuesta = new HashMap<>();
        respuesta.put("mensaje", "Contraseña restablecida");
        return ResponseEntity.ok(respuesta);
    }

    /** Cambio directo: exige la contraseña actual. */
    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(@RequestBody ChangePasswordRequest request) {
        String email = normalizar(request.email());
        Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);

        if (usuario == null || !coincidePassword(request.passwordActual(), usuario.getPassword())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ErrorResponse(
                    "CREDENCIALES_INVALIDAS",
                    "El correo o la contraseña actual son incorrectos."
                ));
        }

        if (request.nuevaPassword() == null || request.nuevaPassword().length() < 6 ||
            request.nuevaPassword().equals(request.passwordActual())) {
            return ResponseEntity.badRequest()
                .body(new ErrorResponse(
                    "PASSWORD_NO_VALIDA",
                    "La nueva contraseña debe tener al menos 6 caracteres y ser distinta de la actual."
                ));
        }

        usuario.setPassword(passwordEncoder.encode(request.nuevaPassword()));
        usuarioRepository.save(usuario);

        Map<String, Object> respuesta = new HashMap<>();
        respuesta.put("mensaje", "Contraseña actualizada");
        return ResponseEntity.ok(respuesta);
    }

    private String normalizar(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    /**Mis misma respuesta para login y registro (LoginResponseDto). */
    private Map<String, Object> datosUsuario(Usuario usuario) {
        Map<String, Object> response = new HashMap<>();
        response.put("id", usuario.getId());
        response.put("nombre", usuario.getNombre());
        response.put("email", usuario.getEmail());
        response.put("rol", usuario.getRol());
        response.put("perfil", usuario.getPerfil());

        // Permisos efectivos: el superadmin siempre; Inspectoría solo si fue autorizada.
        boolean superadmin = usuario.getRol() == Usuario.Rol.ADMIN;
        boolean admin = superadmin || (
            usuario.getPerfil() == Usuario.Perfil.INSPECTORIA &&
            Boolean.TRUE.equals(usuario.getAutorizadoAdmin())
        );
        response.put("esAdmin", admin);
        response.put("esSuperadmin", superadmin);
        return response;
    }
}
