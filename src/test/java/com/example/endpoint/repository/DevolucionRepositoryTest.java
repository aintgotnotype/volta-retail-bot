package com.example.endpoint.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.endpoint.model.Devolucion;
import com.example.endpoint.model.Pedido;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DevolucionRepositoryTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void primerFolioEsDev089() throws Exception {
        Path archivo = tempDir.resolve("devoluciones.json");
        DevolucionRepository repository = new DevolucionRepository(archivo, true, mapper);

        Devolucion devolucion = repository.registrar(pedido("PED-441"), "Me quedó grande");

        assertEquals("DEV-089", devolucion.folio());
        assertEquals(1, mapper.readTree(archivo.toFile()).size());
    }

    @Test
    void folioConsecutivo() throws Exception {
        Path archivo = tempDir.resolve("devoluciones.json");
        Files.writeString(archivo, "[{\"folio\":\"DEV-090\",\"numeroPedido\":\"PED-440\","
                + "\"cliente\":\"X\",\"producto\":\"X\",\"motivo\":\"X\","
                + "\"fechaRegistro\":\"2026-01-01T00:00:00\"}]");
        DevolucionRepository repository = new DevolucionRepository(archivo, false, mapper);

        assertEquals("DEV-091", repository.registrar(pedido("PED-441"), "Motivo").folio());
    }

    @Test
    void reiniciarVaciaArchivo() throws Exception {
        Path archivo = tempDir.resolve("devoluciones.json");
        Files.writeString(archivo, "[{\"folio\":\"DEV-090\",\"numeroPedido\":\"PED-440\","
                + "\"cliente\":\"X\",\"producto\":\"X\",\"motivo\":\"X\","
                + "\"fechaRegistro\":\"2026-01-01T00:00:00\"}]");

        DevolucionRepository repository = new DevolucionRepository(archivo, true, mapper);

        assertTrue(repository.porPedido("PED-440").isEmpty());
        assertEquals("[]", Files.readString(archivo).replaceAll("\\s", ""));
    }

    @Test
    void foliosConcurrentesSonUnicos() throws Exception {
        Path archivo = tempDir.resolve("devoluciones.json");
        DevolucionRepository repository = new DevolucionRepository(archivo, true, mapper);
        ExecutorService pool = Executors.newFixedThreadPool(20);
        try {
            Set<String> folios = ConcurrentHashMap.newKeySet();
            Future<?>[] tareas = new Future<?>[20];
            for (int i = 0; i < tareas.length; i++) {
                int numero = i;
                tareas[i] = pool.submit(() -> folios.add(
                        repository.registrar(pedido("PED-" + (500 + numero)), "Motivo").folio()));
            }
            for (Future<?> tarea : tareas) {
                tarea.get();
            }
            JsonNode archivoJson = mapper.readTree(archivo.toFile());
            assertEquals(20, folios.size());
            assertEquals(20, archivoJson.size());
        } finally {
            pool.shutdownNow();
        }
    }

    private Pedido pedido(String numero) {
        return new Pedido(numero, "Cliente", "Prenda", LocalDate.of(2026, 1, 1), "Entregado", 1);
    }
}
