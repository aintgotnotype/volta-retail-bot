package com.example.endpoint.service;

import java.util.List;

public record CardDevolucion(
        String tipo,
        String folio,
        String pedido,
        String producto,
        String motivo,
        List<String> pasos) {
}
