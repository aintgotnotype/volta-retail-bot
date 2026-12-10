package com.example.endpoint.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.endpoint.repository.CatalogoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogoControllerTest {

    private final CatalogoController controller =
            new CatalogoController(new CatalogoRepository(new ObjectMapper()));

    @Test
    void resumeColoresTallasConStockYPrecio() {
        CatalogoController.ResumenProducto camiseta = buscar("Camiseta Oversize");

        assertEquals(350, camiseta.precio());
        assertEquals(List.of("Negro", "Blanco"), camiseta.colores());
        // L negro tiene stock 0 pero L blanco sí tiene: la talla L aparece una vez.
        assertEquals(List.of("S", "M", "L", "XL"), camiseta.tallas());
    }

    @Test
    void omiteTallasSinStock() {
        CatalogoController.ResumenProducto hoodie = buscar("Hoodie Clásico");

        assertEquals(List.of("M", "L"), hoodie.tallas());
        assertEquals(List.of("Amarillo"), hoodie.colores());
    }

    @Test
    void incluyeTodosLosModelos() {
        assertEquals(6, controller.catalogo().size());
        assertTrue(controller.catalogo().stream().allMatch(p -> !p.tallas().isEmpty()));
    }

    private CatalogoController.ResumenProducto buscar(String nombre) {
        return controller.catalogo().stream()
                .filter(p -> p.producto().equals(nombre))
                .findFirst()
                .orElseThrow();
    }
}
