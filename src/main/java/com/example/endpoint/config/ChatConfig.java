package com.example.endpoint.config;

import com.example.endpoint.repository.DevolucionRepository;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;

@Configuration
public class ChatConfig {

    @Bean
    ObjectMapper retailBotJsonObjectMapper() {
        return new ObjectMapper().findAndRegisterModules();
    }

    @Bean
    DevolucionRepository devolucionRepository(
            @Value("${retailbot.devoluciones.archivo:./data/devoluciones.json}") String archivo,
            @Value("${retailbot.devoluciones.reiniciar-al-arrancar:true}") boolean reiniciar,
            ObjectMapper objectMapper) {
        return new DevolucionRepository(Path.of(archivo), reiniciar, objectMapper);
    }

    @Bean
    ChatMemory chatMemory() {
        return MessageWindowChatMemory.builder().maxMessages(20).build();
    }

    @Bean
    ChatClient chatClient(ChatClient.Builder builder, ChatMemory chatMemory, ResourceLoader resourceLoader) {
        return builder
                .defaultSystem(resourceLoader.getResource("classpath:prompts/system.st"))
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }

    // RAG: busca en pgvector los fragmentos del FAQ más parecidos a la pregunta. Solo se usa en el flujo INFO.
    @Bean
    Advisor ragAdvisor(VectorStore vectorStore, ResourceLoader resourceLoader,
            @Value("${retailbot.rag.top-k:3}") int topK,
            @Value("${retailbot.rag.umbral:0.45}") double umbral) {
        PromptTemplate plantilla = new PromptTemplate(resourceLoader.getResource("classpath:prompts/rag-contexto.st"));
        return QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(SearchRequest.builder().topK(topK).similarityThreshold(umbral).build())
                .promptTemplate(plantilla)
                .build();
    }

    @Bean
    ChatClient extractorClient(ChatClient.Builder builder) {
        return builder
                .defaultOptions(OpenAiChatOptions.builder().temperature(0.0))
                .build();
    }
}
