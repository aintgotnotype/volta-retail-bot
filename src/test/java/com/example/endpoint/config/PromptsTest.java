package com.example.endpoint.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

class PromptsTest {

    private static final String[] ARCHIVOS = {
        "system", "clasificacion", "extraer-producto", "extraer-pedido", "stock",
        "rastreo", "devolucion", "info", "charla", "cierre"
    };

    @Test
    void existenLosDiezPromptsYStockSeRenderiza() {
        Prompts prompts = new Prompts(new DefaultResourceLoader());
        for (String nombre : ARCHIVOS) {
            assertTrue(new DefaultResourceLoader().getResource("classpath:prompts/" + nombre + ".st").exists(), nombre);
        }
        String stock = prompts.render("stock", Map.of("tipo", "FALTAN_DATOS", "datos", "X-DATOS"));
        assertTrue(stock.contains("FALTAN_DATOS") && stock.contains("X-DATOS"));
    }

    @Test
    void ragContextoTieneLosPlaceholdersDelAdvisor() throws IOException {
        var recurso = new DefaultResourceLoader().getResource("classpath:prompts/rag-contexto.st");
        assertTrue(recurso.exists());
        String texto = recurso.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(texto.contains("{question_answer_context}") && texto.contains("{query}"));
    }

    @Test
    void ragContextoNoTapaElCatalogo() throws IOException {
        String texto = new DefaultResourceLoader().getResource("classpath:prompts/rag-contexto.st")
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        // "No tengo ese dato" solo aplica si tampoco responde el CATÁLOGO de las instrucciones.
        assertTrue(texto.contains("tampoco el CATÁLOGO"));
    }

    @Test
    void sinPromptsEnJava() throws IOException {
        Pattern literalDePrompt = Pattern.compile("\\.(?:system|user)\\(\".{31,}?\"\\)", Pattern.DOTALL);
        try (var fuentes = Files.walk(Path.of("src/main/java"))) {
            for (Path archivo : fuentes.filter(path -> path.toString().endsWith(".java")).toList()) {
                assertTrue(!literalDePrompt.matcher(Files.readString(archivo)).find(), archivo.toString());
            }
        }
    }
}
