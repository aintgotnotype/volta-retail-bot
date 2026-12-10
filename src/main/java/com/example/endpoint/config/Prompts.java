package com.example.endpoint.config;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

@Component
public class Prompts {

    private static final Pattern NOMBRE_VALIDO = Pattern.compile("[a-z-]+");

    private final ResourceLoader resourceLoader;
    private final Map<String, PromptTemplate> cache = new ConcurrentHashMap<>();

    public Prompts(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    public String render(String nombre, Map<String, Object> variables) {
        if (nombre == null || !NOMBRE_VALIDO.matcher(nombre).matches()) {
            throw new IllegalArgumentException("Nombre de prompt no válido");
        }
        return cache.computeIfAbsent(nombre, this::cargar).render(variables);
    }

    private PromptTemplate cargar(String nombre) {
        Resource recurso = resourceLoader.getResource("classpath:prompts/" + nombre + ".st");
        if (!recurso.exists()) {
            throw new IllegalArgumentException("No existe el prompt solicitado: " + nombre);
        }
        return new PromptTemplate(recurso);
    }
}
