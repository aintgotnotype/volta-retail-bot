package com.example.endpoint.service.flow;

import com.example.endpoint.model.ResultadoDevolucion;
import com.example.endpoint.model.SolicitudDevolucion;
import com.example.endpoint.service.CardDevolucion;
import com.example.endpoint.service.DevolucionService;
import com.example.endpoint.service.Extractor;
import com.example.endpoint.service.Respuesta;
import com.example.endpoint.state.ConversationStateStore;
import com.example.endpoint.state.Pendiente;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class DevolucionFlow {

    private final Extractor extractor;
    private final DevolucionService devolucionService;
    private final ConversationStateStore estados;

    public DevolucionFlow(
            Extractor extractor,
            DevolucionService devolucionService,
            ConversationStateStore estados) {
        this.extractor = extractor;
        this.devolucionService = devolucionService;
        this.estados = estados;
    }

    public Respuesta preparar(String conversationId, String mensaje, Pendiente pendiente) {
        SolicitudDevolucion solicitud = extractor.pedido(conversationId, mensaje);
        String numero = solicitud == null ? null : solicitud.numeroPedido();
        String motivo = solicitud == null ? null : solicitud.motivo();
        if (pendiente instanceof Pendiente.EsperandoMotivo esperando) {
            numero = esperando.numeroPedido();
        }
        if (numero == null || numero.isBlank()) {
            estados.set(conversationId, new Pendiente.EsperandoPedidoDevolucion());
            return new Respuesta("devolucion", Map.of("caso", "solicitar_numero"), null, false);
        }

        ResultadoDevolucion resultado = devolucionService.evaluar(numero, motivo);
        if (resultado instanceof ResultadoDevolucion.AplicaFaltaMotivo falta) {
            estados.set(conversationId, new Pendiente.EsperandoMotivo(falta.pedido().numero()));
        } else {
            estados.limpiar(conversationId);
        }

        Object card = resultado instanceof ResultadoDevolucion.Registrada registrada
                ? new CardDevolucion(
                        "devolucion",
                        registrada.devolucion().folio(),
                        registrada.devolucion().numeroPedido(),
                        registrada.devolucion().producto(),
                        registrada.devolucion().motivo(),
                        registrada.pasos())
                : null;
        return new Respuesta("devolucion", Map.of("caso", resultado), card, false);
    }
}
