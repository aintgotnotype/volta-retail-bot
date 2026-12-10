package com.example.endpoint.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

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
        ResultadoStock resultado = stockService.consultar(new ConsultaProducto("Playera Zeta", null, null));

        List<String> disponibles = assertInstanceOf(ResultadoStock.NoExiste.class, resultado).disponibles();
        assertEquals(List.of("Cap Volt", "Jogger Urban", "Sudadera Volt"), disponibles);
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
