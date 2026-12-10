package com.example.endpoint.state;

import com.example.endpoint.model.ConsultaProducto;

public sealed interface Pendiente permits
        Pendiente.Ninguno,
        Pendiente.EsperandoDatosProducto,
        Pendiente.EsperandoPedidoRastreo,
        Pendiente.EsperandoPedidoDevolucion,
        Pendiente.EsperandoMotivo {

    record Ninguno() implements Pendiente {
    }

    record EsperandoDatosProducto(ConsultaProducto parcial) implements Pendiente {
    }

    record EsperandoPedidoRastreo() implements Pendiente {
    }

    record EsperandoPedidoDevolucion() implements Pendiente {
    }

    record EsperandoMotivo(String numeroPedido) implements Pendiente {
    }
}
