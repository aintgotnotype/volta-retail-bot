package com.example.endpoint.service.flow;

import com.example.endpoint.model.ConsultaProducto;
import com.example.endpoint.model.ResultadoStock;
import com.example.endpoint.service.Extractor;
import com.example.endpoint.service.Respuesta;
import com.example.endpoint.service.StockService;
import com.example.endpoint.state.ConversationStateStore;
import com.example.endpoint.state.Pendiente;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class StockFlow {

    private final Extractor extractor;
    private final StockService stockService;
    private final ConversationStateStore estados;

    public StockFlow(Extractor extractor, StockService stockService, ConversationStateStore estados) {
        this.extractor = extractor;
        this.stockService = stockService;
        this.estados = estados;
    }

    public Respuesta preparar(String conversationId, String mensaje, ConsultaProducto parcial) {
        ConsultaProducto extraida = extractor.producto(conversationId, mensaje);
        ConsultaProducto consulta = combinar(parcial, extraida);
        ResultadoStock resultado = stockService.consultar(consulta);
        if (resultado instanceof ResultadoStock.FaltanDatos faltan) {
            estados.set(conversationId, new Pendiente.EsperandoDatosProducto(faltan.parcial()));
        } else {
            estados.limpiar(conversationId);
        }
        return new Respuesta("stock", Map.of(
                "resultado", resultado, "tipo", tipo(resultado), "datos", datos(resultado)), null, false);
    }

    /** Etiqueta explícita del caso para stock.st: la decide Java, no el modelo. */
    static String tipo(ResultadoStock resultado) {
        return switch (resultado) {
            case ResultadoStock.Disponible r -> "DISPONIBLE";
            case ResultadoStock.Agotado r -> r.alternativa() == null ? "AGOTADO_SIN_ALTERNATIVA" : "AGOTADO_CON_ALTERNATIVA";
            case ResultadoStock.OtrosColores r -> "OTROS_COLORES";
            case ResultadoStock.NoExiste r -> "NO_EXISTE";
            case ResultadoStock.FaltanDatos r -> "FALTAN_DATOS";
        };
    }

    /** Datos reales en líneas "clave: valor" y una línea por modelo/color con tallas, stock y precio. */
    static String datos(ResultadoStock resultado) {
        return switch (resultado) {
            case ResultadoStock.Disponible r -> "disponible: " + variante(r.producto());
            case ResultadoStock.Agotado r -> "agotado: " + variante(r.pedido())
                    + (r.alternativa() == null ? "" : "\nalternativa más cercana: " + variante(r.alternativa()));
            case ResultadoStock.OtrosColores r -> "no hay " + r.producto() + " talla " + r.talla()
                    + " en el color pedido\nopciones con stock:\n" + resumen(r.opciones());
            case ResultadoStock.NoExiste r -> "producto pedido: " + r.producto() + " (no existe en el catálogo)"
                    + "\nlo que sí hay con stock:\n" + resumen(r.opciones());
            case ResultadoStock.FaltanDatos r -> "falta: " + String.join(", ", r.faltantes())
                    + (r.parcial() == null || r.parcial().producto() == null ? ""
                            : "\nproducto mencionado: " + r.parcial().producto())
                    + "\nopciones con stock:\n" + resumen(r.opciones());
        };
    }

    private static String variante(com.example.endpoint.model.Producto p) {
        return p.producto() + ", talla " + p.talla() + ", color " + p.color() + ", stock " + p.stock()
                + ", precio $" + p.precio();
    }

    /** Agrupa por modelo y color: "- Camiseta Oversize · Negro · $350 · tallas: S (4), M (6)". */
    static String resumen(java.util.List<com.example.endpoint.model.Producto> productos) {
        if (productos.isEmpty()) {
            return "(ninguna)";
        }
        return productos.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        p -> p.producto() + " · " + p.color() + " · $" + p.precio(),
                        java.util.LinkedHashMap::new,
                        java.util.stream.Collectors.mapping(p -> p.talla() + " (" + p.stock() + ")",
                                java.util.stream.Collectors.joining(", "))))
                .entrySet().stream()
                .map(e -> "- " + e.getKey() + " · tallas: " + e.getValue())
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    private ConsultaProducto combinar(ConsultaProducto parcial, ConsultaProducto extraida) {
        if (parcial == null) {
            return extraida == null ? new ConsultaProducto(null, null, null) : extraida;
        }
        if (extraida == null) {
            return parcial;
        }
        return new ConsultaProducto(
                elegir(extraida.producto(), parcial.producto()),
                elegir(extraida.talla(), parcial.talla()),
                elegir(extraida.color(), parcial.color()));
    }

    private String elegir(String nueva, String anterior) {
        return nueva == null || nueva.isBlank() ? anterior : nueva;
    }
}
