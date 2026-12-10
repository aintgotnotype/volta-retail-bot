package com.example.endpoint.state;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

@Component
public class ConversationStateStore {

    private final ConcurrentMap<String, Pendiente> estados = new ConcurrentHashMap<>();

    public Pendiente get(String conversationId) {
        return estados.getOrDefault(conversationId, new Pendiente.Ninguno());
    }

    public void set(String conversationId, Pendiente pendiente) {
        if (pendiente == null || pendiente instanceof Pendiente.Ninguno) {
            limpiar(conversationId);
        } else {
            estados.put(conversationId, pendiente);
        }
    }

    public void limpiar(String conversationId) {
        estados.remove(conversationId);
    }
}
