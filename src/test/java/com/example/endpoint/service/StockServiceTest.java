package com.example.endpoint.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.endpoint.model.ConsultaProducto;
import com.example.endpoint.model.Producto;
import com.example.endpoint.model.ResultadoStock;
import com.example.endpoint.repository.CatalogoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StockServiceTest {

    private StockService stockService;

    @BeforeEach
    void setUp() {
        stockService = new StockService(new CatalogoRepository(new ObjectMapper()));
    }

    @Test
    void tallaMDisponible() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("Sudadera Volt", "M", "Negro"));

        Producto producto = assertInstanceOf(ResultadoStock.Disponible.class, resultado).producto();
        assertEquals(5, producto.stock());
        assertEquals(650, producto.precio());
    }

    @Test
    void tallaLAgotadaOfreceMasCercana() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("Sudadera Volt", "L", "Negro"));

        Producto alternativa = assertInstanceOf(ResultadoStock.Agotado.class, resultado).alternativa();
        assertEquals("M", alternativa.talla());
        assertEquals(5, alternativa.stock());
    }

    @Test
    void joggerMAgotadoOfreceL() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("Jogger Urban", "M", "Gris"));

        Producto alternativa = assertInstanceOf(ResultadoStock.Agotado.class, resultado).alternativa();
        assertEquals("L", alternativa.talla());
        assertEquals(6, alternativa.stock());
    }

    @Test
    void colorInexistenteOfreceOtrosColores() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("Sudadera Volt", "M", "Rojo"));

        List<Producto> opciones = assertInstanceOf(ResultadoStock.OtrosColores.class, resultado).opciones();
        assertEquals(List.of("Negro", "Blanco"), opciones.stream().map(Producto::color).toList());
    }

    @Test
    void productoInexistente() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("Chamarra Zeta", null, null));

        ResultadoStock.NoExiste noExiste = assertInstanceOf(ResultadoStock.NoExiste.class, resultado);
        assertEquals(List.of("Camiseta Oversize", "Cap Volt", "Hoodie Clásico", "Jeans Holgados",
                "Jogger Urban", "Sudadera Volt"), noExiste.disponibles());
        assertTrue(noExiste.opciones().stream().allMatch(p -> p.stock() > 0));
    }

    @Test
    void camisetasGenericoOfreceTallasReales() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("camisetas", null, null));

        ResultadoStock.FaltanDatos faltan = assertInstanceOf(ResultadoStock.FaltanDatos.class, resultado);
        assertEquals("Camiseta Oversize", faltan.parcial().producto());
        assertEquals(List.of("talla"), faltan.faltantes());
        // L negro tiene stock 0: no se ofrece.
        assertEquals(List.of("S Negro", "M Negro", "XL Negro", "M Blanco", "L Blanco"),
                faltan.opciones().stream().map(p -> p.talla() + " " + p.color()).toList());
    }

    @Test
    void colorEnFemeninoEsElMismoColor() {
        // "la negra en L": L negro está agotada → la más cercana del MISMO color es XL negro (empate M/XL → la mayor).
        ResultadoStock.Agotado agotado = assertInstanceOf(ResultadoStock.Agotado.class,
                stockService.consultar(new ConsultaProducto("Camiseta Oversize", "L", "negra")));
        assertEquals("XL", agotado.alternativa().talla());
        assertEquals("Negro", agotado.alternativa().color());
        assertInstanceOf(ResultadoStock.Disponible.class,
                stockService.consultar(new ConsultaProducto("Hoodie Clásico", "M", "amarilla")));
        assertInstanceOf(ResultadoStock.Disponible.class,
                stockService.consultar(new ConsultaProducto("camisetas", "M", "blancas")));
    }

    @Test
    void playeraEsCamiseta() {
        assertInstanceOf(ResultadoStock.Disponible.class,
                stockService.consultar(new ConsultaProducto("playera", "M", "negro")));
    }

    @Test
    void nombreAmbiguoOfreceModelos() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("volt", "M", null));

        ResultadoStock.FaltanDatos faltan = assertInstanceOf(ResultadoStock.FaltanDatos.class, resultado);
        assertEquals(List.of("producto"), faltan.faltantes());
        assertEquals(java.util.Set.of("Sudadera Volt", "Cap Volt"),
                faltan.opciones().stream().map(Producto::producto).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void sinProductoOfreceTodoLoQueHay() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto(null, null, null));

        ResultadoStock.FaltanDatos faltan = assertInstanceOf(ResultadoStock.FaltanDatos.class, resultado);
        assertEquals(6, faltan.opciones().stream().map(Producto::producto).distinct().count());
        assertTrue(faltan.opciones().stream().allMatch(p -> p.stock() > 0));
    }

    @Test
    void faltaTalla() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("Sudadera Volt", null, "Negro"));

        assertEquals(List.of("talla"), assertInstanceOf(ResultadoStock.FaltanDatos.class, resultado).faltantes());
    }

    @Test
    void colorOpcionalSiHayUnSolo() {
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("Cap Volt", "Única", null));

        Producto producto = assertInstanceOf(ResultadoStock.Disponible.class, resultado).producto();
        assertEquals("Blanco", producto.color());
    }

    @Test
    void buscaSinImportarMayusculasNiAcentos() {
        assertInstanceOf(ResultadoStock.Disponible.class,
                stockService.consultar(new ConsultaProducto("SUDADERA volt", "m", "negro")));
        assertInstanceOf(ResultadoStock.Disponible.class,
                stockService.consultar(new ConsultaProducto("cap volt", "unica", "BLANCO")));
    }
}
