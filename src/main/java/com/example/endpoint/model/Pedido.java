package com.example.endpoint.model;

import java.time.LocalDate;

public record Pedido(
        String numero,
        String cliente,
        String producto,
        LocalDate fecha,
        String estado,
        int diasTranscurridos) {
}
