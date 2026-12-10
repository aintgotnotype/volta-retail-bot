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

    public ResultadoStock consultar(ConsultaProducto pedida) {
        if (pedida == null || vacio(pedida.producto())) {
            List<String> faltantes = pedida == null || vacio(pedida.talla())
                    ? List.of("producto", "talla")
                    : List.of("producto");
            return new ResultadoStock.FaltanDatos(pedida, faltantes, conStock(catalogo.todos()));
        }

        List<String> nombres = nombresQueCoinciden(pedida.producto());
        if (nombres.isEmpty()) {
            return new ResultadoStock.NoExiste(
                    pedida.producto(), catalogo.nombresProductos(), conStock(catalogo.todos()));
        }
        if (nombres.size() > 1) {
            // Nombre genérico o ambiguo ("volt", "camisetas" con varios modelos): ofrecer los modelos.
            List<Producto> candidatos = catalogo.todos().stream()
                    .filter(p -> nombres.contains(p.producto()))
                    .toList();
            return new ResultadoStock.FaltanDatos(pedida, List.of("producto"), conStock(candidatos));
        }

        ConsultaProducto consulta = new ConsultaProducto(nombres.getFirst(), pedida.talla(), pedida.color());
        List<Producto> delProducto = catalogo.todos().stream()
                .filter(p -> p.producto().equals(consulta.producto()))
                .toList();
        if (vacio(consulta.talla())) {
            return new ResultadoStock.FaltanDatos(consulta, List.of("talla"), conStock(delProducto));
        }

        String color = consulta.color();
        if (vacio(color)) {
            Set<String> colores = delProducto.stream()
                    .map(Producto::color)
                    .map(Texto::normalizar)
                    .collect(Collectors.toSet());
            if (colores.size() != 1) {
                return new ResultadoStock.FaltanDatos(consulta, List.of("color"), conStock(delProducto));
            }
            color = delProducto.getFirst().color();
        }

        String colorSeleccionado = color;
        List<Producto> delColor = delProducto.stream()
                .filter(p -> mismoColor(p.color(), colorSeleccionado))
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

    /**
     * Nombres del catálogo que coinciden con lo que escribió el cliente: primero coincidencia exacta;
     * si no, los que comparten más palabras (sin plural: "camisetas" encuentra "Camiseta Oversize").
     */
    List<String> nombresQueCoinciden(String producto) {
        List<String> nombres = catalogo.nombresProductos();
        List<String> exactos = nombres.stream().filter(n -> igual(n, producto)).toList();
        if (!exactos.isEmpty()) {
            return exactos;
        }
        List<String> palabras = java.util.Arrays.stream(Texto.normalizar(producto).split("\\s+"))
                .filter(p -> p.length() >= 3)
                .map(StockService::raiz)
                .toList();
        Map<String, Long> puntaje = nombres.stream().collect(Collectors.toMap(
                Function.identity(),
                n -> palabras.stream().filter(Texto.normalizar(n)::contains).count(),
                (a, b) -> a,
                java.util.LinkedHashMap::new));
        long mejor = puntaje.values().stream().mapToLong(Long::longValue).max().orElse(0);
        if (mejor == 0) {
            return List.of();
        }
        return puntaje.entrySet().stream()
                .filter(e -> e.getValue() == mejor)
                .map(Map.Entry::getKey)
                .toList();
    }

    private static String raiz(String palabra) {
        String p = palabra.equals("playera") || palabra.equals("playeras") ? "camiseta" : palabra;
        return p.endsWith("s") && p.length() > 4 ? p.substring(0, p.length() - 1) : p;
    }

    private static List<Producto> conStock(List<Producto> productos) {
        return productos.stream().filter(p -> p.stock() > 0).toList();
    }

    private int indiceTalla(String talla) {
        return TALLAS.indexOf(Texto.normalizar(talla));
    }

    /** Compara colores sin importar género ni número: "negra", "negros" y "Negro" son el mismo color. */
    static boolean mismoColor(String a, String b) {
        return raizColor(a) != null && raizColor(a).equals(raizColor(b));
    }

    private static String raizColor(String color) {
        String c = Texto.normalizar(color);
        if (c == null || c.isBlank()) {
            return null;
        }
        if (c.endsWith("s") && c.length() > 4) {
            c = c.substring(0, c.length() - 1);
        }
        return (c.endsWith("a") || c.endsWith("o")) && c.length() > 3 ? c.substring(0, c.length() - 1) : c;
    }

    private boolean igual(String a, String b) {
        return Texto.normalizar(a) != null && Texto.normalizar(a).equals(Texto.normalizar(b));
    }

    private boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }
}
