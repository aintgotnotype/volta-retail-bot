package com.example.endpoint.rag;

import com.example.endpoint.model.EntradaFaq;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** Carga el FAQ de Volta en el VectorStore (pgvector) al arrancar. */
@Component
public class FaqLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FaqLoader.class);

    private final Resource faq;
    private final ObjectMapper objectMapper;
    private final VectorStore vectorStore;

    public FaqLoader(@Value("classpath:data/faq.json") Resource faq, ObjectMapper objectMapper,
            VectorStore vectorStore) {
        this.faq = faq;
        this.objectMapper = objectMapper;
        this.vectorStore = vectorStore;
    }

    public List<Document> documentos() {
        return leer().stream().map(FaqLoader::aDocumento).toList();
    }

    @Override
    public void run(ApplicationArguments args) {
        List<Document> docs = documentos();
        vectorStore.add(docs);
        log.info("RAG: {} entradas del FAQ indexadas", docs.size());
    }

    private List<EntradaFaq> leer() {
        try (InputStream in = faq.getInputStream()) {
            return objectMapper.readValue(in, new TypeReference<List<EntradaFaq>>() { });
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el FAQ", e);
        }
    }

    // Id determinista: al reiniciar, PgVectorStore actualiza las mismas filas en vez de duplicarlas.
    private static Document aDocumento(EntradaFaq e) {
        String id = UUID.nameUUIDFromBytes(("volta-faq:" + e.id()).getBytes(StandardCharsets.UTF_8)).toString();
        String texto = "Pregunta: " + e.pregunta() + "\nRespuesta: " + e.respuesta();
        return new Document(id, texto, Map.of("id", e.id(), "tema", e.tema()));
    }
}
