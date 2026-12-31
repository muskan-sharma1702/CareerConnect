package edu.cdgi.careerconnect.configuration;

import edu.cdgi.careerconnect.dto.Api.Registration;
import edu.cdgi.careerconnect.service.Accounts;
import jakarta.validation.Validator;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;

@Configuration
public class Startup {
    @Bean
    Clock placementClock(@Value("${careerconnect.zone}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }

    @Bean
    ApplicationRunner initializeAdmin(Accounts accounts, Validator validator,
            @Value("${ADMIN_EMAIL:}") String email, @Value("${ADMIN_PASSWORD:}") String password,
            @Value("${ADMIN_NAME:Placement Administrator}") String name) {
        return args -> {
            if (email.isBlank() && password.isBlank()) return;
            Registration request = new Registration(name, email, password, null);
            if (!validator.validate(request).isEmpty()) {
                throw new IllegalStateException("Set a valid ADMIN_EMAIL, ADMIN_NAME and ADMIN_PASSWORD (10–72 characters).");
            }
            accounts.initializeAdmin(request);
        };
    }
}
