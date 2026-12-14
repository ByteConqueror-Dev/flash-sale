package com.flashsale.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final Duration expiry;

    public AuthController(UserRepository users, PasswordEncoder passwords, JwtEncoder tokens,
                          @Value("${security.jwt.expiry}") Duration expiry) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.expiry = expiry;
    }

    // Printable ASCII keeps the password within BCrypt's 72 byte limit
    public record Credentials(
            @NotNull @Pattern(regexp = "[A-Za-z0-9._-]{3,50}") String username,
            @NotNull @Pattern(regexp = "[ -~]{8,64}") String password) {
    }

    public record Token(String token, long expiresInSeconds) {
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    void register(@Valid @RequestBody Credentials request) {
        try {
            users.save(new AppUser(request.username(), passwords.encode(request.password())));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Username is already taken");
        }
    }

    @PostMapping("/login")
    Token login(@Valid @RequestBody Credentials request) {
        // Same answer for unknown user and wrong password
        var user = users.findByUsername(request.username())
                .filter(u -> passwords.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid username or password"));
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(expiry))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = tokens.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Token(token, expiry.toSeconds());
    }
}
