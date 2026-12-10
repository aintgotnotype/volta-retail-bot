package com.example.endpoint.model;

import java.time.LocalDateTime;

public record Devolucion(
        String folio,
        String numeroPedido,
        String cliente,
        String producto,
        String motivo,
        LocalDateTime fechaRegistro) {
}
