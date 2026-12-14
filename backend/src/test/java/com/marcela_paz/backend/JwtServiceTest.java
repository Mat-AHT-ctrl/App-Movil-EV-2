package com.marcela_paz.backend;

import com.marcela_paz.backend.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** El secreto JWT debe ser obligatorio y seguro en produccion. */
class JwtServiceTest {

    private MockEnvironment entorno(String... perfiles) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(perfiles);
        return env;
    }

    @Test
    void prodSinSecreto_fallaAlArrancar() {
        assertThrows(IllegalStateException.class, () -> new JwtService("", 720, entorno("prod")));
    }

    @Test
    void prodConSecretoDeDesarrollo_fallaAlArrancar() {
        assertThrows(IllegalStateException.class,
            () -> new JwtService(JwtService.SECRETO_DESARROLLO, 720, entorno("prod")));
    }

    @Test
    void prodConSecretoCorto_fallaAlArrancar() {
        assertThrows(IllegalStateException.class, () -> new JwtService("corto", 720, entorno("prod")));
    }

    @Test
    void prodConSecretoLargo_funciona() {
        assertNotNull(new JwtService("clave-segura-de-prueba-con-mas-de-32-caracteres", 720, entorno("prod")));
    }

    @Test
    void localSinSecreto_usaElDeDesarrollo() {
        assertNotNull(new JwtService("", 720, entorno("local")));
    }
}
