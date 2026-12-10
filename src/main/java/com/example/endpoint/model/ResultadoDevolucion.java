package com.example.endpoint.model;

import java.util.List;

public sealed interface ResultadoDevolucion permits
        ResultadoDevolucion.PedidoNoEncontrado,
        ResultadoDevolucion.NoEntregado,
        ResultadoDevolucion.PlazoVencido,
        ResultadoDevolucion.YaRegistrada,
        ResultadoDevolucion.AplicaFaltaMotivo,
        ResultadoDevolucion.Registrada {

    record PedidoNoEncontrado(String numero) implements ResultadoDevolucion {
    }

    record NoEntregado(Pedido pedido) implements ResultadoDevolucion {
    }

    record PlazoVencido(Pedido pedido) implements ResultadoDevolucion {
    }

    record YaRegistrada(Devolucion devolucion) implements ResultadoDevolucion {
    }

    record AplicaFaltaMotivo(Pedido pedido) implements ResultadoDevolucion {
    }

    record Registrada(Devolucion devolucion, List<String> pasos) implements ResultadoDevolucion {
    }
}
