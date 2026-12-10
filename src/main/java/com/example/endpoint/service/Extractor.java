package com.example.endpoint.service;

import com.example.endpoint.config.Prompts;
import com.example.endpoint.model.ConsultaProducto;
import com.example.endpoint.model.SolicitudDevolucion;
import com.example.endpoint.repository.CatalogoRepository;
import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class Extractor {

    private final ChatClient extractorClient;
    private final Prompts prompts;
    private final Historial historial;
    private final CatalogoRepository catalogo;

    public Extractor(
            @Qualifier("extractorClient") ChatClient extractorClient,
            Prompts prompts,
            Historial historial,
            CatalogoRepository catalogo) {
        this.extractorClient = extractorClient;
        this.prompts = prompts;
        this.historial = historial;
        this.catalogo = catalogo;
    }

    public ConsultaProducto producto(String conversationId, String mensaje) {
        try {
            return extractorClient.prompt()
                    .user(prompts.render("extraer-producto", Map.of(
                            "historial", historial.texto(conversationId, 6),
                            "mensaje", mensaje == null ? "" : mensaje,
                            "productos", String.join(", ", catalogo.nombresProductos()))))
                    .call()
                    .entity(ConsultaProducto.class);
        } catch (RuntimeException exception) {
            return new ConsultaProducto(null, null, null);
        }
    }

    public SolicitudDevolucion pedido(String conversationId, String mensaje) {
        try {
            return extractorClient.prompt()
                    .user(prompts.render("extraer-pedido", Map.of(
                            "historial", historial.texto(conversationId, 6),
                            "mensaje", mensaje == null ? "" : mensaje)))
                    .call()
                    .entity(SolicitudDevolucion.class);
        } catch (RuntimeException exception) {
            return new SolicitudDevolucion(null, null);
        }
    }
}
