package com.gestioncomercial.backend;

import com.jayway.jsonpath.JsonPath;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Los recorridos anteriores simulan abrir el formulario antes de actualizarlo.
 * Las pruebas de conflicto envían versiones explícitas y no usan este auxiliar. */
final class VersionesSolicitud {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private VersionesSolicitud() {}

    static RequestPostProcessor actual(MockMvc mvc) {
        return request -> {
            if (!request.getMethod().equals("PUT") || !request.getRequestURI().matches("/api/(clientes|cotizaciones)/[0-9]+")) return request;
            try {
                var respuesta = mvc.perform(get(request.getRequestURI())).andReturn().getResponse();
                if (respuesta.getStatus() != 200) return request;
                var contenido = JSON.readTree(request.getContentAsByteArray());
                if (contenido instanceof ObjectNode objeto) {
                    long version = JsonPath.<Number>read(respuesta.getContentAsString(), "$.version").longValue();
                    objeto.put("version", version);
                    request.setContent(JSON.writeValueAsBytes(objeto));
                }
                return request;
            } catch (Exception ex) {
                throw new IllegalStateException("No se pudo preparar la versión del formulario de prueba", ex);
            }
        };
    }
}
