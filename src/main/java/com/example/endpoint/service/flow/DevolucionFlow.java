package com.example.endpoint.service.flow;

import com.example.endpoint.model.Devolucion;
import com.example.endpoint.model.Pedido;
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
            return new Respuesta("devolucion", Map.of(
                    "caso", "solicitar_numero", "tipo", "SOLICITAR_NUMERO", "datos", "(sin datos)"), null, false);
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
        return new Respuesta("devolucion", Map.of(
                "caso", resultado, "tipo", tipo(resultado), "datos", datos(resultado)), card, false);
    }

    /** Etiqueta explícita del caso para devolucion.st: la decide Java, no el modelo. */
    static String tipo(ResultadoDevolucion resultado) {
        return switch (resultado) {
            case ResultadoDevolucion.PedidoNoEncontrado r -> "PEDIDO_NO_ENCONTRADO";
            case ResultadoDevolucion.NoEntregado r -> "NO_ENTREGADO";
            case ResultadoDevolucion.PlazoVencido r -> "PLAZO_VENCIDO";
            case ResultadoDevolucion.YaRegistrada r -> "YA_REGISTRADA";
            case ResultadoDevolucion.AplicaFaltaMotivo r -> "APLICA_FALTA_MOTIVO";
            case ResultadoDevolucion.Registrada r -> "REGISTRADA";
        };
    }

    /** Datos reales del caso en líneas "clave: valor", para que el modelo no tenga que interpretar objetos Java. */
    static String datos(ResultadoDevolucion resultado) {
        return switch (resultado) {
            case ResultadoDevolucion.PedidoNoEncontrado r -> "pedido: " + r.numero();
            case ResultadoDevolucion.NoEntregado r -> pedido(r.pedido());
            case ResultadoDevolucion.PlazoVencido r -> pedido(r.pedido()) + "\nplazo máximo: 30 días";
            case ResultadoDevolucion.AplicaFaltaMotivo r -> pedido(r.pedido()) + "\nplazo máximo: 30 días";
            case ResultadoDevolucion.YaRegistrada r -> devolucion(r.devolucion());
            case ResultadoDevolucion.Registrada r -> devolucion(r.devolucion())
                    + "\npasos: " + String.join("; ", r.pasos());
        };
    }

    private static String pedido(Pedido p) {
        return "pedido: " + p.numero() + "\nproducto: " + p.producto() + "\nestado: " + p.estado()
                + "\ndías transcurridos: " + p.diasTranscurridos();
    }

    private static String devolucion(Devolucion d) {
        return "folio: " + d.folio() + "\npedido: " + d.numeroPedido() + "\nproducto: " + d.producto()
                + "\nmotivo: " + d.motivo();
    }
}
