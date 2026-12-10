package com.example.endpoint.service;

import com.example.endpoint.model.ConsultaProducto;
import com.example.endpoint.model.Producto;
import com.example.endpoint.model.ResultadoStock;
import com.example.endpoint.repository.CatalogoRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class StockService {

    private static final List<String> TALLAS = List.of("xs", "s", "m", "l", "xl", "xxl");

    private final CatalogoRepository catalogo;

    public StockService(CatalogoRepository catalogo) {
        this.catalogo = catalogo;
    }

    public ResultadoStock consultar(ConsultaProducto consulta) {
        if (consulta == null || vacio(consulta.producto())) {
            List<String> faltantes = consulta == null || vacio(consulta.talla())
                    ? List.of("producto", "talla")
                    : List.of("producto");
            return new ResultadoStock.FaltanDatos(consulta, faltantes);
        }

        List<Producto> delProducto = catalogo.todos().stream()
                .filter(p -> igual(p.producto(), consulta.producto()))
                .toList();
        if (delProducto.isEmpty()) {
            return new ResultadoStock.NoExiste(consulta.producto(), catalogo.nombresProductos());
        }
        if (vacio(consulta.talla())) {
            return new ResultadoStock.FaltanDatos(consulta, List.of("talla"));
        }

        String color = consulta.color();
        if (vacio(color)) {
            Set<String> colores = delProducto.stream()
                    .map(Producto::color)
                    .map(Texto::normalizar)
                    .collect(Collectors.toSet());
            if (colores.size() != 1) {
                return new ResultadoStock.FaltanDatos(consulta, List.of("color"));
            }
            color = delProducto.getFirst().color();
        }

        String colorSeleccionado = color;
        List<Producto> delColor = delProducto.stream()
                .filter(p -> igual(p.color(), colorSeleccionado))
                .toList();
        if (delColor.isEmpty()) {
            List<Producto> opciones = delProducto.stream()
                    .filter(p -> igual(p.talla(), consulta.talla()) && p.stock() > 0)
                    .toList();
            return new ResultadoStock.OtrosColores(consulta.producto(), consulta.talla(), opciones);
        }

        Producto exacto = delColor.stream()
                .filter(p -> igual(p.talla(), consulta.talla()))
                .findFirst()
                .orElse(null);
        if (exacto != null && exacto.stock() > 0) {
            return new ResultadoStock.Disponible(exacto);
        }

        Producto agotado = exacto != null ? exacto : new Producto(
                delColor.getFirst().id(), delColor.getFirst().producto(), consulta.talla(), color,
                0, delColor.getFirst().precio());
        return new ResultadoStock.Agotado(agotado, alternativa(delColor, consulta.talla()));
    }

    private Producto alternativa(List<Producto> variantesColor, String tallaSolicitada) {
        int indiceSolicitado = indiceTalla(tallaSolicitada);
        if (indiceSolicitado < 0) {
            return null;
        }
        Map<String, Integer> indices = TALLAS.stream()
                .collect(Collectors.toMap(Function.identity(), TALLAS::indexOf));
        return variantesColor.stream()
                .filter(p -> p.stock() > 0)
                .filter(p -> indices.containsKey(Texto.normalizar(p.talla())))
                .min(Comparator
                        .comparingInt((Producto p) -> Math.abs(indices.get(Texto.normalizar(p.talla())) - indiceSolicitado))
                        .thenComparing((Producto p) -> indices.get(Texto.normalizar(p.talla())), Comparator.reverseOrder()))
                .orElse(null);
    }

    private int indiceTalla(String talla) {
        return TALLAS.indexOf(Texto.normalizar(talla));
    }

    private boolean igual(String a, String b) {
        return Texto.normalizar(a) != null && Texto.normalizar(a).equals(Texto.normalizar(b));
    }

    private boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }
}
