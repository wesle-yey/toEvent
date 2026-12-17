package com.wesleyey.toEvent.services;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTCreationException;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.wesleyey.toEvent.exception.InvalidTokenException;
import com.wesleyey.toEvent.models.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class TokenService {

    static final Duration TOKEN_TTL = Duration.ofHours(2);
    static final Duration OPT_OUT_TOKEN_TTL = Duration.ofDays(30);
    private static final String OPT_OUT_PURPOSE = "notification-opt-out";

    @Value("${auth.secret.token}")
    private String secret;

    public String generateToken(User user) {
        try {
            Algorithm algorithm = Algorithm.HMAC256(secret);
            return JWT.create()
                    .withIssuer("toEvent-api")
                    .withSubject(user.getEmail())
                    .withClaim("id", user.getId())
                    .withClaim("name", user.getName())
                    .withExpiresAt(generateExpirationDate())
                    .sign(algorithm);
        } catch (JWTCreationException exception) {
            throw new RuntimeException("Erro ao gerar token JWT", exception);
        }
    }

    public String validateToken(String token) {
        try {
            Algorithm algorithm = Algorithm.HMAC256(secret);
            DecodedJWT decoded = JWT.require(algorithm)
                    .withIssuer("toEvent-api")
                    .build()
                    .verify(token);
            if (!decoded.getClaim("purpose").isMissing()) {
                throw new InvalidTokenException("Invalid authentication token purpose");
            }
            return decoded.getSubject();
        } catch (JWTVerificationException ex) {
            throw new InvalidTokenException("Invalid or expired JWT", ex);
        }
    }

    public String generateOptOutToken(String userId) {
        try {
            Algorithm algorithm = Algorithm.HMAC256(secret);
            return JWT.create()
                    .withIssuer("toEvent-api")
                    .withSubject(userId)
                    .withClaim("purpose", OPT_OUT_PURPOSE)
                    .withExpiresAt(Instant.now().plus(OPT_OUT_TOKEN_TTL))
                    .sign(algorithm);
        } catch (JWTCreationException exception) {
            throw new RuntimeException("Erro ao gerar token de opt-out", exception);
        }
    }

    public String validateOptOutToken(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenException("Token de opt-out inválido.");
        }
        try {
            Algorithm algorithm = Algorithm.HMAC256(secret);
            DecodedJWT decoded = JWT.require(algorithm)
                    .withIssuer("toEvent-api")
                    .withClaim("purpose", OPT_OUT_PURPOSE)
                    .build()
                    .verify(token.trim());
            return decoded.getSubject();
        } catch (JWTVerificationException ex) {
            throw new InvalidTokenException("Link de opt-out inválido ou expirado.", ex);
        }
    }

    private Instant generateExpirationDate() {
        // Instant é absoluto (UTC): o fuso horário do servidor não altera a duração do token
        return Instant.now().plus(TOKEN_TTL);
    }
}
