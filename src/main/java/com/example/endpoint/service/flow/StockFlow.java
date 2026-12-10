package com.example.endpoint.service.flow;

import com.example.endpoint.model.ConsultaProducto;
import com.example.endpoint.model.ResultadoStock;
import com.example.endpoint.service.Extractor;
import com.example.endpoint.service.Respuesta;
import com.example.endpoint.service.StockService;
import com.example.endpoint.state.ConversationStateStore;
import com.example.endpoint.state.Pendiente;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class StockFlow {

    private final Extractor extractor;
    private final StockService stockService;
    private final ConversationStateStore estados;

    public StockFlow(Extractor extractor, StockService stockService, ConversationStateStore estados) {
        this.extractor = extractor;
        this.stockService = stockService;
        this.estados = estados;
    }

    public Respuesta preparar(String conversationId, String mensaje, ConsultaProducto parcial) {
        ConsultaProducto extraida = extractor.producto(conversationId, mensaje);
        ConsultaProducto consulta = combinar(parcial, extraida);
        ResultadoStock resultado = stockService.consultar(consulta);
        if (resultado instanceof ResultadoStock.FaltanDatos faltan) {
            estados.set(conversationId, new Pendiente.EsperandoDatosProducto(faltan.parcial()));
        } else {
            estados.limpiar(conversationId);
        }
        return new Respuesta("stock", Map.of("resultado", resultado), null, false);
    }

    private ConsultaProducto combinar(ConsultaProducto parcial, ConsultaProducto extraida) {
        if (parcial == null) {
            return extraida == null ? new ConsultaProducto(null, null, null) : extraida;
        }
        if (extraida == null) {
            return parcial;
        }
        return new ConsultaProducto(
                elegir(extraida.producto(), parcial.producto()),
                elegir(extraida.talla(), parcial.talla()),
                elegir(extraida.color(), parcial.color()));
    }

    private String elegir(String nueva, String anterior) {
        return nueva == null || nueva.isBlank() ? anterior : nueva;
    }
}
