package com.example.endpoint;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class EndpointApplication {

    private static final String API_KEY_NAME = "OPENAI_API_KEY";

    public static void main(String[] args) {
        loadApiKeyFromDotEnv();
        SpringApplication.run(EndpointApplication.class, args);
    }

    private static void loadApiKeyFromDotEnv() {
        if (hasText(System.getenv(API_KEY_NAME)) || hasText(System.getProperty(API_KEY_NAME))) {
            return;
        }

        Path envFile = Path.of(".env");
        if (!Files.isRegularFile(envFile)) {
            return;
        }

        try {
            for (String rawLine : Files.readAllLines(envFile, StandardCharsets.UTF_8)) {
                String line = rawLine.strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.startsWith("export ")) {
                    line = line.substring("export ".length()).strip();
                }
                if (!line.startsWith(API_KEY_NAME + "=")) {
                    continue;
                }

                String value = line.substring(API_KEY_NAME.length() + 1).strip();
                if (value.length() >= 2
                        && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("''") && value.endsWith("''")))) {
                    value = value.substring(1, value.length() - 1);
                }
                if (hasText(value)) {
                    System.setProperty(API_KEY_NAME, value);
                    return;
                }
            }
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo leer el archivo .env", exception);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}