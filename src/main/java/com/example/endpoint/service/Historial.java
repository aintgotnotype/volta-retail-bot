package com.example.endpoint.service;

import java.util.List;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.stereotype.Component;

@Component
public class Historial {

    private final ChatMemory chatMemory;

    public Historial(ChatMemory chatMemory) {
        this.chatMemory = chatMemory;
    }

    public String texto(String conversationId, int cantidad) {
        if (cantidad <= 0) {
            return "";
        }
        List<Message> mensajes = chatMemory.get(conversationId);
        int desde = Math.max(0, mensajes.size() - cantidad);
        return mensajes.subList(desde, mensajes.size()).stream()
                .map(this::formatear)
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    private String formatear(Message mensaje) {
        String rol = mensaje.getMessageType() == MessageType.USER ? "usuario"
                : mensaje.getMessageType() == MessageType.ASSISTANT ? "bot"
                : mensaje.getMessageType().getValue().toLowerCase(java.util.Locale.ROOT);
        return rol + ": " + mensaje.getText();
    }
}
