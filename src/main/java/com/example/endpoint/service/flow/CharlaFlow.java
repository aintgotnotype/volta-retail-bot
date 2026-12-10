package com.example.endpoint.service.flow;

import com.example.endpoint.service.Respuesta;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class CharlaFlow {

    public Respuesta preparar() {
        return new Respuesta("charla", Map.of(), null, false);
    }
}
