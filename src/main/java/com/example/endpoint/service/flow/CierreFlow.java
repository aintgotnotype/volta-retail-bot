package com.example.endpoint.service.flow;

import com.example.endpoint.service.Respuesta;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class CierreFlow {

    public Respuesta preparar() {
        return new Respuesta("cierre", Map.of(), null, true);
    }
}
