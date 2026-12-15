package com.marcela_paz.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marcela_paz.backend.model.ArchivoSubido;
import com.marcela_paz.backend.repository.ArchivoSubidoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Los listados de archivos entregan solo metadatos (sin la columna contenido)
 * y el binario solo se sirve a su dueño o a un administrador.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:archivos_test;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "app.reset.demo=true"
})
@AutoConfigureMockMvc
class ArchivosApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ArchivoSubidoRepository archivoRepository;

    private final ObjectMapper json = new ObjectMapper();

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    @Test
    void listadosNoIncluyenContenido_yElBinarioSoloLoVeElDuenoOAdmin() throws Exception {
        String dueno = "usuario-" + UUID.randomUUID();
        String reservaId = UUID.randomUUID().toString();
        byte[] bytes = "contenido-secreto-de-prueba".getBytes(StandardCharsets.UTF_8);

        ArchivoSubido archivo = archivoRepository.save(ArchivoSubido.builder()
            .usuarioId(dueno)
            .usuarioNombre("Docente Prueba")
            .reservaId(reservaId)
            .nombre("prueba.pdf")
            .tipo("RESERVA")
            .mimeType("application/pdf")
            .tamano((long) bytes.length)
            .fechaSubida(LocalDateTime.now())
            .contenido(bytes)
            .build());

        String admin = login("colegio.marcela.paz14@gmail.com", "Marcelapaz1");

        // 1) Listados: metadatos, sin bytes
        for (String url : new String[] {
            "/api/archivos",
            "/api/archivos/usuario/" + dueno,
            "/api/archivos/reserva/" + reservaId
        }) {
            String body = mvc.perform(get(url).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            JsonNode lista = json.readTree(body);
            assertTrue(lista.isArray() && !lista.isEmpty(), url);
            JsonNode item = null;
            for (JsonNode nodo : lista) {
                if (archivo.getId().equals(nodo.get("id").asText())) {
                    item = nodo;
                }
            }
            assertTrue(item != null, url);
            assertEquals("prueba.pdf", item.get("nombre").asText());
            assertFalse(item.has("contenido"), url);
            assertFalse(body.contains("contenido-secreto-de-prueba"), url);
        }

        // 2) Contenido: el admin puede descargarlo
        byte[] descargado = mvc.perform(get("/api/archivos/" + archivo.getId() + "/contenido")
                .header("Authorization", "Bearer " + admin))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(bytes, descargado);

        // 3) Un solicitante ajeno no puede ver el contenido ni el listado de otro
        String email = "ajeno." + UUID.randomUUID() + "@colegio.cl";
        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Ajeno\",\"email\":\"" + email +
                    "\",\"password\":\"123456\",\"perfil\":\"DOCENTE\"}"))
            .andExpect(status().isOk());
        String ajeno = login(email, "123456");

        mvc.perform(get("/api/archivos/" + archivo.getId() + "/contenido")
                .header("Authorization", "Bearer " + ajeno))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/archivos/usuario/" + dueno)
                .header("Authorization", "Bearer " + ajeno))
            .andExpect(status().isForbidden());
    }
}
