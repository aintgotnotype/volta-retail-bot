package com.example.endpoint.service.flow;

import com.example.endpoint.model.Pedido;
import com.example.endpoint.model.SolicitudDevolucion;
import com.example.endpoint.repository.PedidoRepository;
import com.example.endpoint.service.Extractor;
import com.example.endpoint.service.Respuesta;
import com.example.endpoint.state.ConversationStateStore;
import com.example.endpoint.state.Pendiente;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class RastreoFlow {

    private final Extractor extractor;
    private final PedidoRepository pedidos;
    private final ConversationStateStore estados;

    public RastreoFlow(Extractor extractor, PedidoRepository pedidos, ConversationStateStore estados) {
        this.extractor = extractor;
        this.pedidos = pedidos;
        this.estados = estados;
    }

    public Respuesta preparar(String conversationId, String mensaje) {
        SolicitudDevolucion solicitud = extractor.pedido(conversationId, mensaje);
        String numero = solicitud == null ? null : solicitud.numeroPedido();
        if (numero == null || numero.isBlank()) {
            estados.set(conversationId, new Pendiente.EsperandoPedidoRastreo());
            return new Respuesta("rastreo", Map.of("pedido", "", "noEncontrado", false), null, false);
        }
        Pedido pedido = pedidos.buscar(numero).orElse(null);
        estados.limpiar(conversationId);
        return new Respuesta("rastreo", Map.of(
                "pedido", pedido == null ? "" : pedido,
                "noEncontrado", pedido == null), null, false);
    }
}
