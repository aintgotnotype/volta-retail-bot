package com.example.endpoint.repository;

import com.example.endpoint.model.Producto;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Repository;

@Repository
public class CatalogoRepository {

    private final List<Producto> productos;

    public CatalogoRepository(ObjectMapper objectMapper) {
        try (InputStream input = new ClassPathResource("data/catalogo.json").getInputStream()) {
            this.productos = objectMapper.readValue(input, new TypeReference<>() { });
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo cargar el catálogo de Volta", exception);
        }
    }

    public List<Producto> todos() {
        return productos;
    }

    public List<String> nombresProductos() {
        return productos.stream()
                .map(Producto::producto)
                .distinct()
                .sorted()
                .toList();
    }
}
