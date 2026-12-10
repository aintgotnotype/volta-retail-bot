package com.example.endpoint.service;

import com.example.endpoint.config.Prompts;
import com.example.endpoint.model.ConsultaProducto;
import com.example.endpoint.model.Intencion;
import com.example.endpoint.service.flow.CharlaFlow;
import com.example.endpoint.service.flow.CierreFlow;
import com.example.endpoint.service.flow.DevolucionFlow;
import com.example.endpoint.service.flow.InfoFlow;
import com.example.endpoint.service.flow.RastreoFlow;
import com.example.endpoint.service.flow.StockFlow;
import com.example.endpoint.state.ConversationStateStore;
import com.example.endpoint.state.Pendiente;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import reactor.core.publisher.Flux;

@Service
public class RetailBotService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RetailBotService.class);
    // Una pregunta sobre devolución que trae número de pedido se decide con las reglas en Java, no con el FAQ.
    private static final Pattern PEDIDO = Pattern.compile("PED-\\d+", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEVOLVER = Pattern.compile("devol|reembols|cambi", Pattern.CASE_INSENSITIVE);

    private final IntentClassifier classifier;
    private final ConversationStateStore estados;
    private final StockFlow stock;
    private final RastreoFlow rastreo;
    private final DevolucionFlow devolucion;
    private final InfoFlow info;
    private final CharlaFlow charla;
    private final CierreFlow cierre;
    private final ChatClient chatClient;
    private final Prompts prompts;
    private final ChatMemory chatMemory;
    private final Advisor ragAdvisor;

    public RetailBotService(
            IntentClassifier classifier,
            ConversationStateStore estados,
            StockFlow stock,
            RastreoFlow rastreo,
            DevolucionFlow devolucion,
            InfoFlow info,
            CharlaFlow charla,
            CierreFlow cierre,
            @Qualifier("chatClient") ChatClient chatClient,
            Prompts prompts,
            ChatMemory chatMemory,
            @Qualifier("ragAdvisor") Advisor ragAdvisor) {
        this.classifier = classifier;
        this.estados = estados;
        this.stock = stock;
        this.rastreo = rastreo;
        this.devolucion = devolucion;
        this.info = info;
        this.charla = charla;
        this.cierre = cierre;
        this.chatClient = chatClient;
        this.prompts = prompts;
        this.chatMemory = chatMemory;
        this.ragAdvisor = ragAdvisor;
    }

    public Respuesta preparar(String conversationId, String mensaje) {
        return decidir(conversationId, mensaje).conMensajeCliente(mensaje);
    }

    private Respuesta decidir(String conversationId, String mensaje) {
        Intencion intencion = classifier.clasificar(conversationId, mensaje);
        if (intencion == Intencion.INFO && mensaje != null
                && PEDIDO.matcher(mensaje).find() && DEVOLVER.matcher(mensaje).find()) {
            intencion = Intencion.DEVOLUCION;
        }
        Pendiente pendiente = estados.get(conversationId);
        if (!(pendiente instanceof Pendiente.Ninguno)) {
            Respuesta continuacion = continuarPendiente(conversationId, mensaje, intencion, pendiente);
            if (continuacion != null) {
                return continuacion;
            }
            estados.limpiar(conversationId);
        }
        return enrutar(conversationId, mensaje, intencion, new Pendiente.Ninguno());
    }

    private Respuesta continuarPendiente(String cid, String mensaje, Intencion intencion, Pendiente pendiente) {
        if (pendiente instanceof Pendiente.EsperandoDatosProducto esperando
                && (intencion == Intencion.STOCK || intencion == Intencion.CHARLA)) {
            return stock.preparar(cid, mensaje, esperando.parcial());
        }
        if (pendiente instanceof Pendiente.EsperandoPedidoRastreo
                && (intencion == Intencion.RASTREO || intencion == Intencion.CHARLA)) {
            return rastreo.preparar(cid, mensaje);
        }
        if ((pendiente instanceof Pendiente.EsperandoPedidoDevolucion
                || pendiente instanceof Pendiente.EsperandoMotivo)
                && (intencion == Intencion.DEVOLUCION || intencion == Intencion.CHARLA)) {
            return devolucion.preparar(cid, mensaje, pendiente);
        }
        return null;
    }

    private Respuesta enrutar(String cid, String mensaje, Intencion intencion, Pendiente pendiente) {
        return switch (intencion == null ? Intencion.CHARLA : intencion) {
            case STOCK -> stock.preparar(cid, mensaje, null);
            case RASTREO -> rastreo.preparar(cid, mensaje);
            case DEVOLUCION -> devolucion.preparar(cid, mensaje, pendiente);
            case INFO -> info.preparar(mensaje);
            case DESPEDIDA -> cierre.preparar();
            case CHARLA -> charla.preparar();
        };
    }

    // El RAG (FAQ en pgvector) solo entra en preguntas generales; stock, rastreo y devoluciones usan los JSON.
    List<Advisor> advisorsExtra(Respuesta respuesta) {
        return "info".equals(respuesta.prompt()) ? List.of(ragAdvisor) : List.of();
    }

    public Flux<String> stream(String conversationId, Respuesta respuesta) {
        log.info("[{}] flujo={} caso={} datos={}", conversationId, respuesta.prompt(),
                respuesta.vars().getOrDefault("tipo", "-"),
                String.valueOf(respuesta.vars().getOrDefault("datos", "-")).replace('\n', '|'));
        // Instrucciones de la intención + DATOS reales van como system; el texto del cliente va como user.
        // Así MessageChatMemoryAdvisor guarda la conversación real (cliente/bot) y no las instrucciones.
        String instrucciones = prompts.render("system", Map.of()) + "\n\n"
                + prompts.render(respuesta.prompt(), respuesta.vars());
        String mensajeCliente = respuesta.mensajeCliente().isBlank() ? "(sin mensaje)" : respuesta.mensajeCliente();
        return chatClient.prompt()
                .system(instrucciones)
                .user(mensajeCliente)
                .advisors(advisors -> advisors.param(ChatMemory.CONVERSATION_ID, conversationId))
                .advisors(advisorsExtra(respuesta))
                .stream()
                .content()
                .doFinally(signal -> {
                    if (respuesta.cierra()) {
                        chatMemory.clear(conversationId);
                        estados.limpiar(conversationId);
                    }
                });
    }
}
