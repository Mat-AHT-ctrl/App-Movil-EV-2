package com.marcela_paz.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifica que la API exige token y que el rol se respeta.
 * Usa una BD H2 en memoria para no tocar datos reales.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:seguridad_test;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "app.reset.demo=true"
})
@AutoConfigureMockMvc
class SeguridadApiTest {

    @Autowired
    private MockMvc mvc;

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
    void sinToken_devuelve401() throws Exception {
        mvc.perform(get("/api/notificaciones/usuario/cualquiera/no-leidas"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void loginAdmin_emiteToken() throws Exception {
        String token = login("colegio.marcela.paz14@gmail.com", "Marcelapaz1");
        assertFalse(token == null || token.isBlank());
    }

    @Test
    void solicitante_noPuedeCambiarEstadoEspacio() throws Exception {
        String email = "test.solicitante@colegio.cl";
        String password = "123456";

        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Test Solicitante\",\"email\":\"" + email +
                    "\",\"password\":\"" + password + "\",\"perfil\":\"DOCENTE\"}"))
            .andExpect(status().isOk());

        String token = login(email, password);

        String espacios = mvc.perform(get("/api/espacios"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String espacioId = json.readTree(espacios).get(0).get("id").asText();

        mvc.perform(patch("/api/espacios/" + espacioId + "/estado")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"DISPONIBLE\"}"))
            .andExpect(status().isForbidden());
    }
}
