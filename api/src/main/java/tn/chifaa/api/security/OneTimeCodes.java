package tn.chifaa.api.security;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tn.chifaa.api.ApiException;
import tn.chifaa.api.Settings;

/**
 * Six-digit codes for the simulated SMS and for the staff second factor.
 * ponytail: kept in memory, so they are lost on restart and not shared between two servers.
 * Move them to a table or Redis if the API ever runs on more than one machine.
 */
@Component
public class OneTimeCodes {
    private static final Duration LIFE = Duration.ofMinutes(5);
    private static final int MAX_TRIES = 5;

    private static final class Entry {
        String code;
        Instant expiresAt;
        int failures;
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Settings settings;

    OneTimeCodes(Settings settings) {
        this.settings = settings;
    }

    /** Returns the code so that the caller can show it. A real version would send it instead. */
    public synchronized String issue(String key) {
        if (!settings.simulateSms()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "sms_unavailable", "No SMS provider is configured");
        }
        entries.values().removeIf(e -> e.expiresAt.isBefore(Instant.now()));
        Entry entry = entries.computeIfAbsent(key, k -> new Entry());
        // Failures survive a new code, otherwise asking again would give unlimited tries.
        refuseIfBlocked(entry);
        entry.code = "%06d".formatted(random.nextInt(1_000_000));
        entry.expiresAt = Instant.now().plus(LIFE);
        return entry.code;
    }

    public synchronized void verify(String key, String code) {
        Entry entry = entries.get(key);
        if (entry == null || entry.code == null || entry.expiresAt.isBefore(Instant.now())) {
            throw ApiException.badRequest("code_expired", "Ask for a new code");
        }
        refuseIfBlocked(entry);
        if (!MessageDigest.isEqual(entry.code.getBytes(), code.getBytes())) {
            entry.failures++;
            throw ApiException.badRequest("wrong_code", "Wrong code");
        }
        entries.remove(key);
    }

    /** Counts wrong passwords with the same limit. */
    public synchronized void recordFailure(String key) {
        Entry entry = entries.computeIfAbsent(key, k -> new Entry());
        entry.expiresAt = Instant.now().plus(LIFE);
        entry.failures++;
    }

    public synchronized void refuseIfBlocked(String key) {
        Entry entry = entries.get(key);
        if (entry != null && entry.expiresAt.isAfter(Instant.now())) {
            refuseIfBlocked(entry);
        }
    }

    private static void refuseIfBlocked(Entry entry) {
        if (entry.failures >= MAX_TRIES) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_tries", "Wait five minutes");
        }
    }
}
