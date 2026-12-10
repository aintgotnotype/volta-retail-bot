package com.example.endpoint.service;

import com.example.endpoint.model.Pedido;
import com.example.endpoint.model.ResultadoDevolucion;
import com.example.endpoint.repository.DevolucionRepository;
import com.example.endpoint.repository.PedidoRepository;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class DevolucionService {

    private static final List<String> PASOS = List.of(
            "Tienes 5 días para enviar el paquete",
            "Te llegará la guía de envío a tu correo",
            "O llévalo a la tienda Volta con tu folio");

    private final PedidoRepository pedidos;
    private final DevolucionRepository devoluciones;

    public DevolucionService(PedidoRepository pedidos, DevolucionRepository devoluciones) {
        this.pedidos = pedidos;
        this.devoluciones = devoluciones;
    }

    public ResultadoDevolucion evaluar(String numeroPedido, String motivo) {
        Pedido pedido = pedidos.buscar(numeroPedido).orElse(null);
        if (pedido == null) {
            return new ResultadoDevolucion.PedidoNoEncontrado(numeroPedido);
        }
        if (!"Entregado".equalsIgnoreCase(pedido.estado())) {
            return new ResultadoDevolucion.NoEntregado(pedido);
        }
        if (pedido.diasTranscurridos() > 30) {
            return new ResultadoDevolucion.PlazoVencido(pedido);
        }
        var existente = devoluciones.porPedido(pedido.numero());
        if (existente.isPresent()) {
            return new ResultadoDevolucion.YaRegistrada(existente.get());
        }
        if (motivo == null || motivo.isBlank()) {
            return new ResultadoDevolucion.AplicaFaltaMotivo(pedido);
        }
        return new ResultadoDevolucion.Registrada(devoluciones.registrar(pedido, motivo.strip()), PASOS);
    }
}
