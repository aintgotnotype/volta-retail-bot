package com.example.endpoint.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.endpoint.service.CardDevolucion;
import com.example.endpoint.service.Respuesta;
import com.example.endpoint.service.RetailBotService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;

class ChatControllerTest {

    private RetailBotService service;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        service = mock(RetailBotService.class);
        client = WebTestClient.bindToController(new ChatController(service, new com.fasterxml.jackson.databind.ObjectMapper()))
                .controllerAdvice(new OpenAiExceptionHandler())
                .build();
    }

    @Test
    void streamEmiteTokensCardYFin() {
        ChatRequest request = new ChatRequest("c-1", "devolución lista");
        Respuesta respuesta = new Respuesta("devolucion", Map.of(),
                new CardDevolucion("devolucion", "DEV-089", "PED-441", "Sudadera Volt M", "Motivo", List.of("Paso")),
                true);
        when(service.preparar("c-1", "devolución lista")).thenReturn(respuesta);
        when(service.stream("c-1", respuesta)).thenReturn(Flux.just("Listo", " folio"));

        List<ServerSentEvent<String>> eventos = client.post().uri("/api/chat/stream")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM)
                .returnResult(new ParameterizedTypeReference<ServerSentEvent<String>>() { })
                .getResponseBody().collectList().block();

        assertEquals(List.of("token", "token", "card", "fin"),
                eventos.stream().map(ServerSentEvent::event).toList());
        assertEquals("\" folio\"", eventos.get(1).data());
    }

    @Test
    void mensajeVacioDevuelve400() {
        client.post().uri("/api/chat/stream")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new ChatRequest("c-1", "   "))
                .exchange()
                .expectStatus().isBadRequest();

        verify(service, never()).preparar("c-1", "   ");
    }

    @Test
    void errorDelModeloEmiteEventoError() {
        ChatRequest request = new ChatRequest("c-1", "hola");
        Respuesta respuesta = new Respuesta("charla", Map.of(), null, false);
        when(service.preparar("c-1", "hola")).thenReturn(respuesta);
        when(service.stream("c-1", respuesta))
                .thenReturn(Flux.concat(Flux.just("Hola"), Flux.error(new RuntimeException("fallo"))));

        List<ServerSentEvent<String>> eventos = client.post().uri("/api/chat/stream")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .exchange()
                .expectStatus().isOk()
                .returnResult(new ParameterizedTypeReference<ServerSentEvent<String>>() { })
                .getResponseBody().collectList().block();

        assertEquals(List.of("token", "error"), eventos.stream().map(ServerSentEvent::event).toList());
    }

    @Test
    void streamTextoDevuelveSoloTexto() {
        Respuesta respuesta = new Respuesta("charla", Map.of(), null, false);
        when(service.preparar("c-1", "hola")).thenReturn(respuesta);
        when(service.stream("c-1", respuesta)).thenReturn(Flux.just("Listo", " folio"));

        List<String> partes = client.get().uri(uri -> uri.path("/api/chat/stream-texto")
                        .queryParam("conversationId", "c-1").queryParam("message", "hola").build())
                .exchange()
                .expectStatus().isOk()
                .returnResult(String.class)
                .getResponseBody().collectList().block();

        assertEquals("Listo folio", String.join("", partes));
    }
}
