package com.example.endpoint.service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Plan de respuesta de un flujo: qué plantilla .st usar, con qué datos, la tarjeta a mostrar,
 * si la sesión se cierra y el mensaje original del cliente (lo que se guarda en la memoria).
 */
public record Respuesta(String prompt, Map<String, Object> vars, Object card, boolean cierra, String mensajeCliente) {

    public Respuesta {
        vars = vars == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(vars));
        mensajeCliente = mensajeCliente == null ? "" : mensajeCliente;
    }

    public Respuesta(String prompt, Map<String, Object> vars, Object card, boolean cierra) {
        this(prompt, vars, card, cierra, "");
    }

    public Respuesta conMensajeCliente(String mensaje) {
        return new Respuesta(prompt, vars, card, cierra, mensaje);
    }
}
