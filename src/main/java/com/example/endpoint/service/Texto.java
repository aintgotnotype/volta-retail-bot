package com.example.endpoint.service;

import java.text.Normalizer;
import java.util.Locale;

public final class Texto {

    private Texto() {
    }

    public static String normalizar(String texto) {
        if (texto == null) {
            return null;
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    public static String normalizarPedido(String numero) {
        if (numero == null) {
            return null;
        }
        String digitos = numero.replaceAll("[^0-9]", "");
        return digitos.isEmpty() ? null : "PED-" + digitos;
    }
}
