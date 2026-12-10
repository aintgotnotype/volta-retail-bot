package com.example.endpoint.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.example.endpoint.model.ResultadoDevolucion;
import com.example.endpoint.repository.DevolucionRepository;
import com.example.endpoint.repository.PedidoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DevolucionServiceTest {

    @TempDir
    Path tempDir;

    private DevolucionService service;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        service = new DevolucionService(
                new PedidoRepository(mapper),
                new DevolucionRepository(tempDir.resolve("devoluciones.json"), true, mapper));
    }

    @Test
    void ped441SinMotivo() {
        assertInstanceOf(ResultadoDevolucion.AplicaFaltaMotivo.class, service.evaluar("PED-441", null));
    }

    @Test
    void ped441ConMotivo() {
        ResultadoDevolucion.Registrada resultado = assertInstanceOf(ResultadoDevolucion.Registrada.class,
                service.evaluar("PED-441", "Me quedó grande"));
        assertEquals("DEV-089", resultado.devolucion().folio());
        assertEquals(3, resultado.pasos().size());
    }

    @Test
    void ped442() {
        assertInstanceOf(ResultadoDevolucion.NoEntregado.class, service.evaluar("PED-442", "Motivo"));
    }

    @Test
    void ped443() {
        assertInstanceOf(ResultadoDevolucion.PlazoVencido.class, service.evaluar("PED-443", "Motivo"));
    }

    @Test
    void ped999() {
        assertInstanceOf(ResultadoDevolucion.PedidoNoEncontrado.class, service.evaluar("PED-999", "Motivo"));
    }

    @Test
    void segundaVez() {
        String folio = assertInstanceOf(ResultadoDevolucion.Registrada.class,
                service.evaluar("PED-441", "Motivo")).devolucion().folio();
        ResultadoDevolucion.YaRegistrada resultado = assertInstanceOf(ResultadoDevolucion.YaRegistrada.class,
                service.evaluar("PED-441", "Otro motivo"));
        assertEquals(folio, resultado.devolucion().folio());
    }
}
