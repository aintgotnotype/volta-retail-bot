package com.example.endpoint.service.flow;

import com.example.endpoint.service.Respuesta;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class InfoFlow {

    public Respuesta preparar(String mensaje) {
        return new Respuesta("info", Map.of("mensaje", mensaje == null ? "" : mensaje), null, false);
    }
}
