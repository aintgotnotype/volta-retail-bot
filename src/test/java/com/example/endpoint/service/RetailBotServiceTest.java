package com.example.endpoint.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.endpoint.model.ConsultaProducto;
import com.example.endpoint.model.Intencion;
import com.example.endpoint.model.ResultadoDevolucion;
import com.example.endpoint.model.ResultadoStock;
import com.example.endpoint.model.SolicitudDevolucion;
import com.example.endpoint.repository.CatalogoRepository;
import com.example.endpoint.repository.DevolucionRepository;
import com.example.endpoint.repository.PedidoRepository;
import com.example.endpoint.service.flow.CharlaFlow;
import com.example.endpoint.service.flow.CierreFlow;
import com.example.endpoint.service.flow.DevolucionFlow;
import com.example.endpoint.service.flow.InfoFlow;
import com.example.endpoint.service.flow.RastreoFlow;
import com.example.endpoint.service.flow.StockFlow;
import com.example.endpoint.state.ConversationStateStore;
import com.example.endpoint.state.Pendiente;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RetailBotServiceTest {

    @TempDir
    Path tempDir;

    private IntentClassifier classifier;
    private Extractor extractor;
    private ConversationStateStore estados;
    private RetailBotService service;
    private Advisor ragAdvisor;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        classifier = mock(IntentClassifier.class);
        ragAdvisor = mock(Advisor.class);
        extractor = mock(Extractor.class);
        estados = new ConversationStateStore();
        CatalogoRepository catalogo = new CatalogoRepository(mapper);
        PedidoRepository pedidos = new PedidoRepository(mapper);
        DevolucionRepository devoluciones = new DevolucionRepository(tempDir.resolve("devoluciones.json"), true, mapper);
        StockFlow stock = new StockFlow(extractor, new StockService(catalogo), estados);
        RastreoFlow rastreo = new RastreoFlow(extractor, pedidos, estados);
        DevolucionFlow devolucion = new DevolucionFlow(extractor,
                new DevolucionService(pedidos, devoluciones), estados);
        service = new RetailBotService(classifier, estados, stock, rastreo, devolucion,
                new InfoFlow(catalogo), new CharlaFlow(), new CierreFlow(), null, null, null, ragAdvisor);
    }
    @Test
    void politicaConNumeroDePedidoVaAlFlujoDeDevolucion() {
        String mensaje = "¿cuál es la política de devoluciones de PED-441?";
        when(classifier.clasificar("c-1", mensaje)).thenReturn(Intencion.INFO);
        when(extractor.pedido("c-1", mensaje)).thenReturn(new SolicitudDevolucion("PED-441", null));

        Respuesta respuesta = service.preparar("c-1", mensaje);

        assertEquals("devolucion", respuesta.prompt());
        assertInstanceOf(ResultadoDevolucion.AplicaFaltaMotivo.class, respuesta.vars().get("caso"));
    }

    @Test
    void politicaSinNumeroDePedidoSigueEnInfo() {
        when(classifier.clasificar("c-1", "¿cuál es la política de devoluciones?")).thenReturn(Intencion.INFO);
        assertEquals("info", service.preparar("c-1", "¿cuál es la política de devoluciones?").prompt());
    }

    @Test
    void soloInfoUsaRag() {
        assertEquals(List.of(ragAdvisor), service.advisorsExtra(new Respuesta("info", Map.of(), null, false)));
        for (String flujo : List.of("stock", "devolucion", "rastreo", "charla", "cierre")) {
            assertEquals(List.of(), service.advisorsExtra(new Respuesta(flujo, Map.of(), null, false)), flujo);
        }
    }

    @Test
    void infoIncluyeCatalogoConStock() {
        when(classifier.clasificar("c-1", "¿qué más venden?")).thenReturn(Intencion.INFO);

        Respuesta respuesta = service.preparar("c-1", "¿qué más venden?");

        String catalogo = respuesta.vars().get("catalogo").toString();
        assertTrue(catalogo.contains("Jeans Holgados") && catalogo.contains("Hoodie Clásico"));
        // L negro de la camiseta tiene stock 0: no aparece.
        assertTrue(catalogo.contains("Camiseta Oversize · Negro · $350 · tallas: S (4), M (8), XL (3)"));
    }

    @Test
    void stockAgotado() {
        when(classifier.clasificar("c-1", "¿Tienes L negra?")).thenReturn(Intencion.STOCK);
        when(extractor.producto("c-1", "¿Tienes L negra?"))
                .thenReturn(new ConsultaProducto("Sudadera Volt", "L", "Negro"));

        Respuesta respuesta = service.preparar("c-1", "¿Tienes L negra?");

        assertEquals("stock", respuesta.prompt());
        assertInstanceOf(ResultadoStock.Agotado.class, respuesta.vars().get("resultado"));
        assertNull(respuesta.card());
    }

    @Test
    void devolucionEnDosTurnos() {
        when(classifier.clasificar("c-1", "Quiero devolver PED-441")).thenReturn(Intencion.DEVOLUCION);
        when(classifier.clasificar("c-1", "me quedó grande")).thenReturn(Intencion.CHARLA);
        when(extractor.pedido("c-1", "Quiero devolver PED-441"))
                .thenReturn(new SolicitudDevolucion("PED-441", null));
        when(extractor.pedido("c-1", "me quedó grande"))
                .thenReturn(new SolicitudDevolucion(null, "me quedó grande"));

        Respuesta primera = service.preparar("c-1", "Quiero devolver PED-441");
        assertInstanceOf(ResultadoDevolucion.AplicaFaltaMotivo.class, primera.vars().get("caso"));
        assertEquals(new Pendiente.EsperandoMotivo("PED-441"), estados.get("c-1"));

        Respuesta segunda = service.preparar("c-1", "me quedó grande");
        ResultadoDevolucion.Registrada resultado = assertInstanceOf(
                ResultadoDevolucion.Registrada.class, segunda.vars().get("caso"));
        assertEquals("DEV-089", resultado.devolucion().folio());
        assertInstanceOf(CardDevolucion.class, segunda.card());
        assertInstanceOf(Pendiente.Ninguno.class, estados.get("c-1"));
    }

    @Test
    void devolucionSinNumero() {
        when(classifier.clasificar("c-1", "Quiero devolverlo")).thenReturn(Intencion.DEVOLUCION);
        when(classifier.clasificar("c-1", "PED-441")).thenReturn(Intencion.CHARLA);
        when(extractor.pedido("c-1", "Quiero devolverlo"))
                .thenReturn(new SolicitudDevolucion(null, null));
        when(extractor.pedido("c-1", "PED-441"))
                .thenReturn(new SolicitudDevolucion("PED-441", null));

        service.preparar("c-1", "Quiero devolverlo");
        assertInstanceOf(Pendiente.EsperandoPedidoDevolucion.class, estados.get("c-1"));

        Respuesta respuesta = service.preparar("c-1", "PED-441");
        assertInstanceOf(ResultadoDevolucion.AplicaFaltaMotivo.class, respuesta.vars().get("caso"));
        assertEquals(new Pendiente.EsperandoMotivo("PED-441"), estados.get("c-1"));
    }

    @Test
    void plazoVencidoCierraFlujo() {
        when(classifier.clasificar("c-1", "Devolver PED-443")).thenReturn(Intencion.DEVOLUCION);
        when(extractor.pedido("c-1", "Devolver PED-443"))
                .thenReturn(new SolicitudDevolucion("PED-443", "Ya no lo quiero"));

        Respuesta respuesta = service.preparar("c-1", "Devolver PED-443");

        assertInstanceOf(ResultadoDevolucion.PlazoVencido.class, respuesta.vars().get("caso"));
        assertInstanceOf(Pendiente.Ninguno.class, estados.get("c-1"));
        assertFalse(respuesta.cierra());
    }

    @Test
    void plazoVencidoSinMotivoNoPideMotivo() {
        when(classifier.clasificar("c-1", "quiero devolver el PED-443")).thenReturn(Intencion.DEVOLUCION);
        when(extractor.pedido("c-1", "quiero devolver el PED-443"))
                .thenReturn(new SolicitudDevolucion("PED-443", null));

        Respuesta respuesta = service.preparar("c-1", "quiero devolver el PED-443");

        assertEquals("PLAZO_VENCIDO", respuesta.vars().get("tipo"));
        org.junit.jupiter.api.Assertions.assertTrue(
                respuesta.vars().get("datos").toString().contains("días transcurridos: 45"));
        assertInstanceOf(Pendiente.Ninguno.class, estados.get("c-1"));
    }

    @Test
    void noEntregadoSinMotivoNoPideMotivo() {
        when(classifier.clasificar("c-1", "devolver PED-442")).thenReturn(Intencion.DEVOLUCION);
        when(extractor.pedido("c-1", "devolver PED-442")).thenReturn(new SolicitudDevolucion("PED-442", null));

        Respuesta respuesta = service.preparar("c-1", "devolver PED-442");

        assertEquals("NO_ENTREGADO", respuesta.vars().get("tipo"));
        assertInstanceOf(Pendiente.Ninguno.class, estados.get("c-1"));
    }

    @Test
    void cambioDeTemaCancelaPendiente() {
        estados.set("c-1", new Pendiente.EsperandoMotivo("PED-441"));
        when(classifier.clasificar("c-1", "¿Hay jogger?" )).thenReturn(Intencion.STOCK);
        when(extractor.producto("c-1", "¿Hay jogger?"))
                .thenReturn(new ConsultaProducto("Jogger Urban", "S", "Gris"));

        Respuesta respuesta = service.preparar("c-1", "¿Hay jogger?");

        assertEquals("stock", respuesta.prompt());
        assertInstanceOf(Pendiente.Ninguno.class, estados.get("c-1"));
    }

    @Test
    void faltaTallaYLuegoLaDa() {
        when(classifier.clasificar("c-1", "Sudadera Volt negra")).thenReturn(Intencion.STOCK);
        when(classifier.clasificar("c-1", "en M")).thenReturn(Intencion.CHARLA);
        when(extractor.producto("c-1", "Sudadera Volt negra"))
                .thenReturn(new ConsultaProducto("Sudadera Volt", null, "Negro"));
        when(extractor.producto("c-1", "en M"))
                .thenReturn(new ConsultaProducto(null, "M", null));

        Respuesta primera = service.preparar("c-1", "Sudadera Volt negra");
        assertInstanceOf(ResultadoStock.FaltanDatos.class, primera.vars().get("resultado"));
        assertInstanceOf(Pendiente.EsperandoDatosProducto.class, estados.get("c-1"));

        Respuesta segunda = service.preparar("c-1", "en M");
        assertInstanceOf(ResultadoStock.Disponible.class, segunda.vars().get("resultado"));
        assertInstanceOf(Pendiente.Ninguno.class, estados.get("c-1"));
    }

    @Test
    void despedidaCierra() {
        when(classifier.clasificar("c-1", "No, gracias")).thenReturn(Intencion.DESPEDIDA);

        Respuesta respuesta = service.preparar("c-1", "No, gracias");

        assertEquals("cierre", respuesta.prompt());
        assertTrue(respuesta.cierra());
    }
}
