package com.marcela_paz.backend.controller;

import com.marcela_paz.backend.model.ArchivoSubido;
import com.marcela_paz.backend.repository.ArchivoSubidoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Subida y descarga de archivos/fotos.
 *
 * POST es multipart para recibir el archivo real; el resto responde JSON
 * liviano (sin los bytes) salvo /contenido, que devuelve el binario.
 */
@RestController
@RequestMapping("/api/archivos")
public class ArchivoController {

    private static final ZoneId ZONA_COLEGIO = ZoneId.of("America/Santiago");

    @Autowired
    private ArchivoSubidoRepository archivoRepository;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> subir(
        @RequestParam("file") MultipartFile file,
        @RequestParam("usuarioId") String usuarioId,
        @RequestParam(value = "usuarioNombre", required = false) String usuarioNombre,
        @RequestParam(value = "reservaId", required = false) String reservaId,
        @RequestParam(value = "tipo", required = false) String tipo
    ) throws IOException {

        if (file.isEmpty()) {
            throw new IllegalArgumentException("ARCHIVO_VACIO");
        }

        ArchivoSubido guardado = archivoRepository.save(ArchivoSubido.builder()
            .usuarioId(usuarioId)
            .usuarioNombre(usuarioNombre)
            .reservaId((reservaId == null || reservaId.isBlank()) ? null : reservaId)
            .nombre(file.getOriginalFilename() == null ? "archivo" : file.getOriginalFilename())
            .tipo(tipo)
            .mimeType(file.getContentType())
            .tamano(file.getSize())
            .fechaSubida(LocalDateTime.now(ZONA_COLEGIO))
            .contenido(file.getBytes())
            .build());

        return ResponseEntity.ok(datos(guardado));
    }

    /** Lista para el admin: todos los archivos subidos por cualquier usuario. */
    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> listar() {
        return archivoRepository
            .findAllByOrderByFechaSubidaDesc(ArchivoSubidoRepository.ArchivoResumen.class)
            .stream().map(this::datos).toList();
    }

    @GetMapping("/usuario/{usuarioId}")
    public List<Map<String, Object>> listarPorUsuario(
        @PathVariable String usuarioId,
        org.springframework.security.core.Authentication authentication
    ) {
        validarPropietario(usuarioId, authentication);
        return archivoRepository
            .findByUsuarioIdOrderByFechaSubidaDesc(usuarioId, ArchivoSubidoRepository.ArchivoResumen.class)
            .stream().map(this::datos).toList();
    }

    /** Cada usuario solo accede a lo suyo; el admin a todo. */
    private com.marcela_paz.backend.security.UsuarioAutenticado principal(
        org.springframework.security.core.Authentication authentication
    ) {
        return (com.marcela_paz.backend.security.UsuarioAutenticado) authentication.getPrincipal();
    }

    private void validarPropietario(
        String usuarioId,
        org.springframework.security.core.Authentication authentication
    ) {
        var principal = principal(authentication);
        if (!principal.esAdmin() && !principal.id().equals(usuarioId)) {
            throw new org.springframework.security.access.AccessDeniedException("No autorizado");
        }
    }

    /** Autoriza por dueño sin traer el contenido binario del archivo. */
    private void validarPropietarioArchivo(
        String id,
        org.springframework.security.core.Authentication authentication
    ) {
        var propietario = archivoRepository.findPropietarioById(id)
            .orElseThrow(() -> new IllegalArgumentException("ARCHIVO_NO_ENCONTRADO"));
        validarPropietario(propietario.getUsuarioId(), authentication);
    }

    @GetMapping("/reserva/{reservaId}")
    public List<Map<String, Object>> listarPorReserva(@PathVariable String reservaId) {
        return archivoRepository
            .findByReservaIdOrderByFechaSubidaDesc(reservaId, ArchivoSubidoRepository.ArchivoResumen.class)
            .stream().map(this::datos).toList();
    }

    /** Bytes del archivo, para que la app lo descargue y lo abra en el visor. */
    @GetMapping("/{id}/contenido")
    public ResponseEntity<byte[]> contenido(
        @PathVariable String id,
        org.springframework.security.core.Authentication authentication
    ) {
        validarPropietarioArchivo(id, authentication);
        ArchivoSubido archivo = archivoRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("ARCHIVO_NO_ENCONTRADO"));

        String nombre = archivo.getNombre() == null ? "archivo" : archivo.getNombre();
        MediaType tipo;
        try {
            tipo = archivo.getMimeType() == null
                ? MediaType.APPLICATION_OCTET_STREAM
                : MediaType.parseMediaType(archivo.getMimeType());
        } catch (Exception ex) {
            tipo = MediaType.APPLICATION_OCTET_STREAM;
        }

        return ResponseEntity.ok()
            .contentType(tipo)
            .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + nombre + "\"")
            .body(archivo.getContenido());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(
        @PathVariable String id,
        org.springframework.security.core.Authentication authentication
    ) {
        validarPropietarioArchivo(id, authentication);
        archivoRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private Map<String, Object> datos(ArchivoSubidoRepository.ArchivoResumen archivo) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", archivo.getId());
        resp.put("usuarioId", archivo.getUsuarioId());
        resp.put("usuarioNombre", archivo.getUsuarioNombre());
        resp.put("reservaId", archivo.getReservaId());
        resp.put("nombre", archivo.getNombre());
        resp.put("tipo", archivo.getTipo());
        resp.put("mimeType", archivo.getMimeType());
        resp.put("tamano", archivo.getTamano());
        resp.put("fechaSubida", archivo.getFechaSubida());
        return resp;
    }

    private Map<String, Object> datos(ArchivoSubido archivo) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", archivo.getId());
        resp.put("usuarioId", archivo.getUsuarioId());
        resp.put("usuarioNombre", archivo.getUsuarioNombre());
        resp.put("reservaId", archivo.getReservaId());
        resp.put("nombre", archivo.getNombre());
        resp.put("tipo", archivo.getTipo());
        resp.put("mimeType", archivo.getMimeType());
        resp.put("tamano", archivo.getTamano());
        resp.put("fechaSubida", archivo.getFechaSubida());
        return resp;
    }
}
