package com.example.endpoint.controller;

import com.example.endpoint.service.Respuesta;
import com.example.endpoint.service.RetailBotService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.Callable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
public class ChatController {

    private static final String ERROR_AMIGABLE = "No pude completar la respuesta. Intenta de nuevo en un momento.";

    private final RetailBotService retailBotService;
    private final ObjectMapper objectMapper;

    public ChatController(RetailBotService retailBotService, ObjectMapper objectMapper) {
        this.retailBotService = retailBotService;
        this.objectMapper = objectMapper;
    }

    @PostMapping(value = "/api/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> stream(@RequestBody ChatRequest request) {
        validar(request == null ? null : request.conversationId(), request == null ? null : request.message());
        return Mono.fromCallable((Callable<Respuesta>) () -> retailBotService.preparar(
                        request.conversationId(), request.message()))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(respuesta -> flujoEventos(request.conversationId(), respuesta))
                .onErrorResume(error -> Flux.just(evento("error", ERROR_AMIGABLE)));
    }

    // text/plain (no SSE): en SSE el espacio inicial de cada "data:" se descarta y los tokens se pegarían.
    @GetMapping(value = "/api/chat/stream-texto", produces = "text/plain;charset=UTF-8")
    public Flux<String> streamTexto(
            @RequestParam String conversationId,
            @RequestParam String message) {
        validar(conversationId, message);
        return Mono.fromCallable((Callable<Respuesta>) () -> retailBotService.preparar(conversationId, message))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(respuesta -> retailBotService.stream(conversationId, respuesta));
    }

    private Flux<ServerSentEvent<String>> flujoEventos(String conversationId, Respuesta respuesta) {
        Flux<ServerSentEvent<String>> tokens = retailBotService.stream(conversationId, respuesta)
                .map(token -> evento("token", serializar(token)));
        Flux<ServerSentEvent<String>> tarjeta = respuesta.card() == null
                ? Flux.empty()
                : Flux.just(evento("card", serializar(respuesta.card())));
        Flux<ServerSentEvent<String>> fin = respuesta.cierra()
                ? Flux.just(evento("fin", "{}"))
                : Flux.empty();
        return Flux.concat(tokens, tarjeta, fin);
    }

    private void validar(String conversationId, String message) {
        if (message == null || message.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El mensaje no puede estar vacío.");
        }
        if (conversationId == null || conversationId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falta el identificador de conversación.");
        }
    }

    private ServerSentEvent<String> evento(String tipo, String data) {
        return ServerSentEvent.<String>builder().event(tipo).data(data).build();
    }

    private String serializar(Object valor) {
        try {
            return objectMapper.writeValueAsString(valor);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("No se pudo preparar el evento del chat", exception);
        }
    }
}
