package com.example.endpoint.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ClassPathResource;

class FaqLoaderTest {

    private VectorStore vectorStore;
    private FaqLoader loader;

    @BeforeEach
    void setUp() {
        vectorStore = mock(VectorStore.class);
        loader = new FaqLoader(new ClassPathResource("data/faq.json"),
                new ObjectMapper().findAndRegisterModules(), vectorStore);
    }

    @Test
    void tieneAlMenos15Entradas() {
        List<Document> docs = loader.documentos();
        assertTrue(docs.size() >= 15);
        assertEquals(18, docs.size());
    }

    @Test
    void ningunaVacia() {
        for (Document doc : loader.documentos()) {
            assertFalse(doc.getText().isBlank());
            assertTrue(doc.getText().contains("Pregunta: "));
            assertTrue(doc.getText().contains("Respuesta: "));
            assertTrue(doc.getMetadata().containsKey("id"));
            assertTrue(doc.getMetadata().containsKey("tema"));
        }
    }

    @Test
    void idsSonEstables() {
        List<String> primera = loader.documentos().stream().map(Document::getId).toList();
        List<String> segunda = loader.documentos().stream().map(Document::getId).toList();
        assertEquals(primera, segunda);
        String esperado = UUID.nameUUIDFromBytes("volta-faq:faq-01".getBytes(StandardCharsets.UTF_8)).toString();
        assertEquals(esperado, primera.get(0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void runIndexaTodo() throws Exception {
        loader.run(null);
        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore, times(1)).add(captor.capture());
        assertEquals(18, captor.getValue().size());
    }
}
