package es.daw2a.bshipalong.config;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CORS simple: un único origen de desarrollo configurable, los métodos que la
 * API usa y las cabeceras Authorization/Content-Type. Un origen ajeno no
 * recibe permisos: el preflight se rechaza y la respuesta no lleva allow-origin.
 */
class CorsHttpTest {

    private static final String ORIGEN_POR_DEFECTO = "http://localhost:5173";
    private static final String ORIGEN_AJENO = "http://origen-ajeno.invalid";

    @SpringBootTest
    @AutoConfigureMockMvc
    @Nested
    class OrigenPorDefecto {
        @Autowired MockMvc mvc;

        @Test
        void preflightPermitidoConOrigenYMetodoDeLaApi() throws Exception {
            // Preflight sobre una ruta protegida: el preflight se atiende
            // antes de la autorización y no exige token.
            mvc.perform(options("/api/games/1")
                            .header(HttpHeaders.ORIGIN, ORIGEN_POR_DEFECTO)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "DELETE")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGEN_POR_DEFECTO))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, not("*")))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("DELETE")))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, containsString("Authorization")))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, containsString("Content-Type")));
        }

        @Test
        void preflightRechazadoParaOrigenAjeno() throws Exception {
            mvc.perform(options("/auth/login")
                            .header(HttpHeaders.ORIGIN, ORIGEN_AJENO)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                    .andExpect(status().isForbidden())
                    .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        }

        @Test
        void respuestaRealEcoDelOrigenConfigurado() throws Exception {
            mvc.perform(get("/api/games").header(HttpHeaders.ORIGIN, ORIGEN_POR_DEFECTO))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGEN_POR_DEFECTO));
        }
    }

    @SpringBootTest(properties = "app.cors.allowed-origin=http://localhost:3000")
    @AutoConfigureMockMvc
    @Nested
    class OrigenConfigurable {
        @Autowired MockMvc mvc;

        @Test
        void usaElOrigenConfiguradoYRechazaElResto() throws Exception {
            mvc.perform(options("/api/games")
                            .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"));
            mvc.perform(options("/api/games")
                            .header(HttpHeaders.ORIGIN, ORIGEN_POR_DEFECTO)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                    .andExpect(status().isForbidden());
        }
    }
}
