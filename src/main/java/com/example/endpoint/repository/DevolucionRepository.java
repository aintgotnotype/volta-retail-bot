package com.example.endpoint.repository;

import com.example.endpoint.model.Devolucion;
import com.example.endpoint.model.Pedido;
import com.example.endpoint.service.Texto;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DevolucionRepository {

    private final Path archivo;
    private final ObjectMapper objectMapper;
    private final List<Devolucion> devoluciones;

    public DevolucionRepository(Path archivo, boolean reiniciar, ObjectMapper objectMapper) {
        this.archivo = archivo.toAbsolutePath().normalize();
        // Copia propia: fechas legibles (ISO-8601) en devoluciones.json y JSON indentado para revisarlo en la demo.
        this.objectMapper = objectMapper.copy().findAndRegisterModules()
                .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        try {
            Path padre = this.archivo.getParent();
            if (padre != null) {
                Files.createDirectories(padre);
            }
            if (reiniciar || !Files.exists(this.archivo)) {
                this.devoluciones = new ArrayList<>();
                guardar();
            } else {
                this.devoluciones = new ArrayList<>(this.objectMapper.readValue(
                        this.archivo.toFile(), new TypeReference<List<Devolucion>>() { }));
            }
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo preparar el archivo de devoluciones", exception);
        }
    }

    public synchronized Devolucion registrar(Pedido pedido, String motivo) {
        int consecutivoAnterior = devoluciones.stream()
                .map(Devolucion::folio)
                .mapToInt(DevolucionRepository::numeroFolio)
                .max()
                .orElse(88);
        String folio = String.format("DEV-%03d", Math.max(88, consecutivoAnterior) + 1);
        Devolucion devolucion = new Devolucion(
                folio,
                Texto.normalizarPedido(pedido.numero()),
                pedido.cliente(),
                pedido.producto(),
                motivo,
                LocalDateTime.now());
        devoluciones.add(devolucion);
        try {
            guardar();
        } catch (IOException exception) {
            devoluciones.remove(devolucion);
            throw new IllegalStateException("No se pudo guardar la devolución", exception);
        }
        return devolucion;
    }

    public synchronized Optional<Devolucion> porPedido(String numero) {
        String normalizado = Texto.normalizarPedido(numero);
        if (normalizado == null) {
            return Optional.empty();
        }
        return devoluciones.stream()
                .filter(devolucion -> normalizado.equals(Texto.normalizarPedido(devolucion.numeroPedido())))
                .findFirst();
    }

    private void guardar() throws IOException {
        Path temporal = archivo.resolveSibling(archivo.getFileName() + ".tmp");
        objectMapper.writeValue(temporal.toFile(), devoluciones);
        try {
            Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static int numeroFolio(String folio) {
        if (folio == null || !folio.matches("DEV-\\d+")) {
            return 0;
        }
        return Integer.parseInt(folio.substring(4));
    }
}
