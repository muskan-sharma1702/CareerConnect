package edu.cdgi.careerconnect.configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty("careerconnect.desktop.stop-file")
public class DesktopShutdown implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(DesktopShutdown.class);
    private final ConfigurableApplicationContext context;
    private final Path signal;

    public DesktopShutdown(ConfigurableApplicationContext context,
            @Value("${careerconnect.desktop.stop-file}") String file) {
        this.context = context;
        this.signal = Path.of(file);
    }

    @Override
    public void run(ApplicationArguments args) {
        Thread.ofPlatform().daemon().name("careerconnect-desktop-shutdown").start(this::awaitSignal);
    }

    private void awaitSignal() {
        String expected = signal.getFileName().toString();
        while (context.isActive()) {
            try {
                Thread.sleep(400);
                if (Files.isRegularFile(signal) && Files.size(signal) < 100
                        && expected.equals(Files.readString(signal).strip())) {
                    Files.deleteIfExists(signal);
                    LOG.info("Graceful shutdown requested by the CareerConnect desktop launcher");
                    context.close();
                    return;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException error) {
                LOG.warn("Could not read the local shutdown signal", error);
            }
        }
    }
}
