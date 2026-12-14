package com.marcela_paz.backend.security;

import com.marcela_paz.backend.model.Usuario;
import com.marcela_paz.backend.repository.UsuarioRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Lee el header "Authorization: Bearer ..." y deja el usuario en el contexto.
 * Los permisos se recalculan desde la BD en cada request: si el superadmin
 * revoca una autorización, se aplica de inmediato (no espera al token).
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepository;

    public JwtAuthFilter(JwtService jwtService, UsuarioRepository usuarioRepository) {
        this.jwtService = jwtService;
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = jwtService.validar(header.substring(7));
                Usuario usuario = usuarioRepository.findById(claims.getSubject()).orElse(null);
                if (usuario != null) {
                    boolean superadmin = usuario.getRol() == Usuario.Rol.ADMIN;
                    boolean admin = superadmin || (
                        usuario.getPerfil() == Usuario.Perfil.INSPECTORIA &&
                        Boolean.TRUE.equals(usuario.getAutorizadoAdmin())
                    );

                    UsuarioAutenticado principal = new UsuarioAutenticado(
                        usuario.getId(),
                        usuario.getEmail(),
                        usuario.getNombre(),
                        usuario.getRol().name(),
                        usuario.getPerfil().name(),
                        admin,
                        superadmin
                    );

                    List<SimpleGrantedAuthority> autoridades = new ArrayList<>();
                    autoridades.add(new SimpleGrantedAuthority("ROLE_" + usuario.getRol().name()));
                    if (admin) autoridades.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
                    if (superadmin) autoridades.add(new SimpleGrantedAuthority("ROLE_SUPERADMIN"));

                    var auth = new UsernamePasswordAuthenticationToken(
                        principal, null, autoridades
                    );
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (Exception ex) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
