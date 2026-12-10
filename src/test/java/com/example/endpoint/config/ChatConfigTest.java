package com.example.endpoint.config;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.DefaultResourceLoader;

class ChatConfigTest {

    @Test
    void ragCorreDespuesDeMemoria() {
        Advisor rag = new ChatConfig().ragAdvisor(mock(VectorStore.class), new DefaultResourceLoader(), 3, 0.5);
        int memoria = MessageChatMemoryAdvisor.builder(MessageWindowChatMemory.builder().build()).build().getOrder();
        // La memoria debe guardar el mensaje original antes de que el RAG lo aumente con el FAQ.
        assertTrue(rag.getOrder() > memoria);
    }
}
