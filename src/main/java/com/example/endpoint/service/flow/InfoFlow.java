package com.example.endpoint.service.flow;

import com.example.endpoint.repository.CatalogoRepository;
import com.example.endpoint.service.Respuesta;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class InfoFlow {

    private final CatalogoRepository catalogo;

    public InfoFlow(CatalogoRepository catalogo) {
        this.catalogo = catalogo;
    }

    public Respuesta preparar(String mensaje) {
        String resumen = StockFlow.resumen(catalogo.todos().stream().filter(p -> p.stock() > 0).toList());
        return new Respuesta("info", Map.of(
                "mensaje", mensaje == null ? "" : mensaje,
                "catalogo", resumen), null, false);
    }
}
