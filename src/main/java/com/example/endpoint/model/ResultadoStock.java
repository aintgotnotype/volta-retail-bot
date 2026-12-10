package com.example.endpoint.model;

import java.util.List;

public sealed interface ResultadoStock permits
        ResultadoStock.Disponible,
        ResultadoStock.Agotado,
        ResultadoStock.OtrosColores,
        ResultadoStock.NoExiste,
        ResultadoStock.FaltanDatos {

    record Disponible(Producto producto) implements ResultadoStock {
    }

    record Agotado(Producto pedido, Producto alternativa) implements ResultadoStock {
    }

    record OtrosColores(String producto, String talla, List<Producto> opciones) implements ResultadoStock {
    }

    record NoExiste(String producto, List<String> disponibles) implements ResultadoStock {
    }

    record FaltanDatos(ConsultaProducto parcial, List<String> faltantes) implements ResultadoStock {
    }
}
