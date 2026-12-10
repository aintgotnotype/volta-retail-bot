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

    /** El producto pedido no existe; {@code opciones} son las variantes con stock de todo el catálogo. */
    record NoExiste(String producto, List<String> disponibles, List<Producto> opciones) implements ResultadoStock {
    }

    /**
     * Falta algún dato para consultar; {@code opciones} son las variantes reales con stock que el bot
     * puede ofrecer (las del producto si se conoce, o todo el catálogo si no).
     */
    record FaltanDatos(ConsultaProducto parcial, List<String> faltantes, List<Producto> opciones)
            implements ResultadoStock {
    }
}
