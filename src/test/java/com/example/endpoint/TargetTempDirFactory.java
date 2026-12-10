package com.example.endpoint;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.extension.AnnotatedElementContext;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.io.TempDirFactory;

/**
 * Crea los @TempDir dentro de target/test-tmp. En Windows el antivirus a veces retiene un instante el
 * devoluciones.json recién escrito y JUnit falla al borrar la carpeta; por eso no se borran al terminar
 * (ver junit-platform.properties) y se limpian con "mvnw clean".
 */
public class TargetTempDirFactory implements TempDirFactory {

    @Override
    public Path createTempDirectory(AnnotatedElementContext elementContext, ExtensionContext extensionContext)
            throws IOException {
        Path base = Path.of("target", "test-tmp");
        Files.createDirectories(base);
        return Files.createTempDirectory(base, "junit");
    }
}
