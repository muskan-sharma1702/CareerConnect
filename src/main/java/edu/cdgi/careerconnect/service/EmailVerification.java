package edu.cdgi.careerconnect.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static edu.cdgi.careerconnect.exception.ApiException.bad;

@Service
public class EmailVerification {
    public enum Purpose { SIGNUP, EMAIL_CHANGE, RECRUITER_EMAIL_CHANGE, ADMIN_EMAIL_CHANGE, COMPANY_CONTACT }

    private static final Duration LIFETIME = Duration.ofMinutes(10);
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;
    private final boolean localDemo;
    private final Path directory;

    public EmailVerification(Clock clock, @Value("${careerconnect.otp.local-demo}") boolean localDemo,
                             @Value("${careerconnect.otp.directory}") String directory) {
        this.clock = clock;
        this.localDemo = localDemo;
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public synchronized Map<String, String> issue(HttpServletRequest request, Purpose purpose, String email) {
        if (!localDemo || !isLoopback(request.getRemoteAddr()) ||
                !java.util.Set.of("localhost", "127.0.0.1", "::1", "[::1]").contains(request.getServerName())) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Email verification delivery is unavailable.");
        }
        HttpSession session = request.getSession();
        String key = purpose.name();
        Instant now = clock.instant();
        Challenge previous = (Challenge) session.getAttribute(key);
        if (previous != null && previous.issued.plusSeconds(30).isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Wait 30 seconds before requesting a new code.");
        }
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        String id = UUID.randomUUID().toString();
        try {
            Files.createDirectories(directory);
            try (var files = Files.newDirectoryStream(directory, "*.code")) {
                for (Path file : files) {
                    if (Files.getLastModifiedTime(file).toInstant().plus(LIFETIME).isBefore(now)) Files.deleteIfExists(file);
                }
            }
            Files.writeString(path(id), code, StandardOpenOption.CREATE_NEW);
        } catch (IOException error) {
            throw new IllegalStateException("Could not write the local verification code.", error);
        }
        if (previous != null) remove(previous.id);
        session.setAttribute(key, new Challenge(id, Accounts.emailKey(email), digest(id, code), now));
        return Map.of("mode", "local-demo", "file", path(id).toString());
    }

    public synchronized void verify(HttpServletRequest request, Purpose purpose, String email, String code) {
        HttpSession session = request.getSession(false);
        String key = purpose.name();
        Challenge challenge = session == null ? null : (Challenge) session.getAttribute(key);
        if (challenge == null || challenge.attempts >= 5 ||
                !challenge.issued.plus(LIFETIME).isAfter(clock.instant())) {
            if (challenge != null) remove(challenge.id);
            throw bad("Request a new verification code.");
        }
        challenge.attempts++;
        if (!challenge.email.equals(Accounts.emailKey(email)) ||
                !MessageDigest.isEqual(challenge.digest, digest(challenge.id, code))) {
            if (challenge.attempts == 5) remove(challenge.id);
            throw bad("The verification code is incorrect.");
        }
        session.removeAttribute(key);
        remove(challenge.id);
    }

    private Path path(String id) {
        return directory.resolve(id + ".code");
    }

    private void remove(String id) {
        try {
            Files.deleteIfExists(path(id));
        } catch (IOException error) {
            // An expired file is harmless and will be collected on a later request.
        }
    }

    private static boolean isLoopback(String address) {
        try {
            return InetAddress.getByName(address).isLoopbackAddress();
        } catch (IOException error) {
            return false;
        }
    }

    private static byte[] digest(String id, String code) {
        try {
            return MessageDigest.getInstance("SHA-256").digest((id + code).getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static final class Challenge {
        final String id;
        final String email;
        final byte[] digest;
        final Instant issued;
        int attempts;

        Challenge(String id, String email, byte[] digest, Instant issued) {
            this.id = id;
            this.email = email;
            this.digest = digest;
            this.issued = issued;
        }
    }
}
