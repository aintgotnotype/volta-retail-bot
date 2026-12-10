package com.example.endpoint.repository;

import com.example.endpoint.model.Pedido;
import com.example.endpoint.service.Texto;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Repository;

@Repository
public class PedidoRepository {

    private final List<Pedido> pedidos;

    public PedidoRepository(ObjectMapper objectMapper) {
        try (InputStream input = new ClassPathResource("data/pedidos.json").getInputStream()) {
            this.pedidos = objectMapper.findAndRegisterModules().readValue(input, new TypeReference<>() { });
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudieron cargar los pedidos de Volta", exception);
        }
    }

    public Optional<Pedido> buscar(String numero) {
        String normalizado = Texto.normalizarPedido(numero);
        if (normalizado == null) {
            return Optional.empty();
        }
        return pedidos.stream().filter(pedido -> pedido.numero().equals(normalizado)).findFirst();
    }
}
