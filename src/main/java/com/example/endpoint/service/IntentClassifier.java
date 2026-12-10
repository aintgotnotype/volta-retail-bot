package com.example.endpoint.service;

import com.example.endpoint.config.Prompts;
import com.example.endpoint.model.ClasificacionIntencion;
import com.example.endpoint.model.Intencion;
import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class IntentClassifier {

    private final ChatClient extractorClient;
    private final Prompts prompts;
    private final Historial historial;

    public IntentClassifier(
            @Qualifier("extractorClient") ChatClient extractorClient,
            Prompts prompts,
            Historial historial) {
        this.extractorClient = extractorClient;
        this.prompts = prompts;
        this.historial = historial;
    }

    public Intencion clasificar(String conversationId, String mensaje) {
        try {
            ClasificacionIntencion resultado = extractorClient.prompt()
                    .user(prompts.render("clasificacion", Map.of(
                            "historial", historial.texto(conversationId, 6),
                            "mensaje", mensaje == null ? "" : mensaje)))
                    .call()
                    .entity(ClasificacionIntencion.class);
            return resultado == null || resultado.intencion() == null ? Intencion.CHARLA : resultado.intencion();
        } catch (RuntimeException exception) {
            return Intencion.CHARLA;
        }
    }
}
