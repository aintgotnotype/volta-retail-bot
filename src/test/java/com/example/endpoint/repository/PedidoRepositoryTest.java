package com.example.endpoint.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class PedidoRepositoryTest {

    private final PedidoRepository repository = new PedidoRepository(new ObjectMapper());

    @Test
    void normalizaNumeroDePedido() {
        assertEquals("PED-441", repository.buscar("ped441").orElseThrow().numero());
        assertEquals("PED-441", repository.buscar("PED 441").orElseThrow().numero());
        assertEquals("PED-441", repository.buscar("ped-441").orElseThrow().numero());
        assertTrue(repository.buscar("PED-999").isEmpty());
    }
}
