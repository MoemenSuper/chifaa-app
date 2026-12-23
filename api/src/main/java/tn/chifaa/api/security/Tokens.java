package tn.chifaa.api.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;
import tn.chifaa.api.ApiException;
import tn.chifaa.api.Settings;

/** Signed tokens (JWT) with a limited life. The "kind" stops one sort of token being used as another. */
@Component
public class Tokens {
    public static final String USER = "user";
    public static final String STAFF = "staff";
    /** Phone verified, account not created yet. */
    public static final String SIGNUP = "signup";
    /** Staff password verified, second factor still missing. */
    public static final String SECOND_FACTOR = "second_factor";

    private final Algorithm algorithm;

    Tokens(Settings settings) {
        algorithm = Algorithm.HMAC256(settings.jwtSecret());
    }

    public String create(String kind, String subject) {
        Duration life = switch (kind) {
            case USER -> Duration.ofDays(7);
            case STAFF -> Duration.ofHours(1);
            case SIGNUP -> Duration.ofMinutes(30);
            default -> Duration.ofMinutes(5);
        };
        return create(kind, subject, life);
    }

    String create(String kind, String subject, Duration life) {
        return JWT.create().withSubject(subject).withClaim("kind", kind)
                .withExpiresAt(Instant.now().plus(life)).sign(algorithm);
    }

    /** Returns the subject, or refuses the request. */
    public String read(String token, String kind) {
        try {
            return JWT.require(algorithm).withClaim("kind", kind).build().verify(token).getSubject();
        } catch (JWTVerificationException e) {
            throw ApiException.unauthorized("invalid_token", "Invalid or expired token");
        }
    }
}
