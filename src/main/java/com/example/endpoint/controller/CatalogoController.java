package com.example.endpoint.controller;

import com.example.endpoint.model.Producto;
import com.example.endpoint.repository.CatalogoRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Resumen de solo lectura del catálogo para las tarjetas de la tienda: así la página muestra precio,
 * colores y tallas reales de catalogo.json en vez de datos escritos a mano en el HTML.
 */
@RestController
public class CatalogoController {

    private static final List<String> ORDEN_TALLAS = List.of("XS", "S", "M", "L", "XL", "XXL", "Única");

    private final CatalogoRepository catalogo;

    public CatalogoController(CatalogoRepository catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping("/api/catalogo")
    public List<ResumenProducto> catalogo() {
        Map<String, List<Producto>> porModelo = new LinkedHashMap<>();
        catalogo.todos().forEach(p -> porModelo.computeIfAbsent(p.producto(), k -> new java.util.ArrayList<>()).add(p));
        return porModelo.entrySet().stream()
                .map(e -> resumir(e.getKey(), e.getValue()))
                .toList();
    }

    private ResumenProducto resumir(String nombre, List<Producto> variantes) {
        List<Producto> conStock = variantes.stream().filter(p -> p.stock() > 0).toList();
        int precio = variantes.stream().mapToInt(Producto::precio).min().orElse(0);
        List<String> colores = conStock.stream().map(Producto::color).distinct().toList();
        List<String> tallas = conStock.stream()
                .map(Producto::talla)
                .distinct()
                .sorted(java.util.Comparator.comparingInt(CatalogoController::indiceTalla))
                .toList();
        return new ResumenProducto(nombre, precio, colores, tallas);
    }

    private static int indiceTalla(String talla) {
        int i = ORDEN_TALLAS.indexOf(talla);
        return i < 0 ? ORDEN_TALLAS.size() : i;
    }

    public record ResumenProducto(String producto, int precio, List<String> colores, List<String> tallas) {
    }
}
