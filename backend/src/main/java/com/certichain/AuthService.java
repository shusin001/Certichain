package com.certichain;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final String username;
    private final String passwordHash;
    private final ConcurrentHashMap<String, Instant> sessions = new ConcurrentHashMap<>();
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AuthService(@Value("${demo.issuer.username:}") String username,
                       @Value("${demo.issuer.password:}") String password) {
        this.username = username;
        this.passwordHash = password.isBlank() ? "" : encoder.encode(password);
    }
    public String login(String user, String password) {
        if (username.isBlank() || passwordHash.isBlank() || !username.equals(user) || !encoder.matches(password, passwordHash))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid demo credentials");
        byte[] bytes = new byte[32]; new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.put(token, Instant.now().plusSeconds(8 * 60 * 60));
        return token;
    }
    public String requireIssuer(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer "))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Issuer sign-in required");
        String token = authorization.substring(7);
        Instant expiry = sessions.get(token);
        if (expiry == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Issuer permission required");
        if (expiry.isBefore(Instant.now())) { sessions.remove(token); throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session expired"); }
        return username;
    }
}
