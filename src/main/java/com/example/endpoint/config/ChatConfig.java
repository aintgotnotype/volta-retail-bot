package com.example.endpoint.config;

import com.example.endpoint.repository.DevolucionRepository;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.openai.OpenAiChatOptions;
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

    @Bean
    ChatClient extractorClient(ChatClient.Builder builder) {
        return builder
                .defaultOptions(OpenAiChatOptions.builder().temperature(0.0))
                .build();
    }
}
