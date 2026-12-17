package com.wesleyey.toEvent.services;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wesleyey.toEvent.models.PushSubscription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

/**
 * Envia notificações Web Push usando VAPID (RFC 8292) e criptografia aes128gcm (RFC 8291),
 * utilizando exclusivamente APIs criptográficas padrão do Java 17 e java-jwt.
 */
@Service
public class WebPushService {

    public enum PushSendStatus {
        SENT,
        SIMULATED,
        EXPIRED_SUBSCRIPTION,
        FAILED
    }

    private static final Logger logger = LoggerFactory.getLogger(WebPushService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final byte[] WEBPUSH_INFO_PREFIX = "WebPush: info\0".getBytes(StandardCharsets.UTF_8);
    private static final byte[] CEK_INFO = "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.UTF_8);
    private static final byte[] NONCE_INFO = "Content-Encoding: nonce\0".getBytes(StandardCharsets.UTF_8);

    private final String vapidPublicKey;
    private final String vapidPrivateKey;
    private final String vapidSubject;
    private volatile HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ECParameterSpec p256Spec;

    public WebPushService(
            @Value("${vapid.public.key:}") String vapidPublicKey,
            @Value("${vapid.private.key:}") String vapidPrivateKey,
            @Value("${vapid.subject:mailto:contato@toevent.app}") String vapidSubject) {
        this.vapidPublicKey = vapidPublicKey != null ? vapidPublicKey.trim() : "";
        this.vapidPrivateKey = vapidPrivateKey != null ? vapidPrivateKey.trim() : "";
        this.vapidSubject = (vapidSubject != null && !vapidSubject.isBlank())
                ? vapidSubject.trim()
                : "mailto:contato@toevent.app";
        this.objectMapper = new ObjectMapper();
        this.p256Spec = initP256Spec();
    }

    private HttpClient getHttpClient() {
        HttpClient client = this.httpClient;
        if (client == null) {
            synchronized (this) {
                client = this.httpClient;
                if (client == null) {
                    client = HttpClient.newBuilder()
                            .connectTimeout(Duration.ofSeconds(10))
                            .build();
                    this.httpClient = client;
                }
            }
        }
        return client;
    }

    public boolean isConfigured() {
        return !vapidPublicKey.isEmpty() && !vapidPrivateKey.isEmpty();
    }

    public String getPublicKey() {
        return vapidPublicKey;
    }

    public boolean isAllowedPushEndpoint(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(endpoint.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())) {
                return false;
            }
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return false;
            }
            String lowerHost = host.toLowerCase();
            if ("localhost".equals(lowerHost) || lowerHost.endsWith(".local") || lowerHost.endsWith(".internal")) {
                return false;
            }
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (address.isAnyLocalAddress()
                        || address.isLoopbackAddress()
                        || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {
                    return false;
                }
            }
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public PushSendStatus sendNotification(PushSubscription subscription, Map<String, Object> payloadMap) {
        if (subscription == null || !subscription.isActive()) {
            return PushSendStatus.FAILED;
        }

        try {
            String jsonPayload = objectMapper.writeValueAsString(payloadMap);

            if (!isConfigured()) {
                logger.info("[DEV/TEST] VAPID não configurado. Simulação de Web Push para endpoint {}: {}",
                        abbreviateEndpoint(subscription.getEndpoint()), jsonPayload);
                return PushSendStatus.SIMULATED;
            }

            if (!isAllowedPushEndpoint(subscription.getEndpoint())) {
                logger.warn("Endpoint Web Push rejeitado por política de segurança: {}",
                        abbreviateEndpoint(subscription.getEndpoint()));
                return PushSendStatus.FAILED;
            }

            URI endpointUri = URI.create(subscription.getEndpoint());
            String audience = endpointUri.getScheme() + "://" + endpointUri.getAuthority();
            String vapidJwt = buildVapidJwt(audience);
            byte[] encryptedBody = encryptPayload(
                    jsonPayload.getBytes(StandardCharsets.UTF_8),
                    subscription.getP256dh(),
                    subscription.getAuth()
            );

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(endpointUri)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "vapid t=" + vapidJwt + ", k=" + vapidPublicKey)
                    .header("Content-Type", "application/octet-stream")
                    .header("Content-Encoding", "aes128gcm")
                    .header("TTL", "86400")
                    .header("Urgency", "normal")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(encryptedBody))
                    .build();

            HttpResponse<String> response = getHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();

            if (status >= 200 && status < 300) {
                return PushSendStatus.SENT;
            }
            if (status == 404 || status == 410) {
                logger.info("Inscrição Web Push expirada (HTTP {}): {}",
                        status, abbreviateEndpoint(subscription.getEndpoint()));
                return PushSendStatus.EXPIRED_SUBSCRIPTION;
            }

            logger.warn("Falha ao enviar Web Push (HTTP {}): {}", status, response.body());
            return PushSendStatus.FAILED;
        } catch (Exception ex) {
            logger.error("Erro ao enviar Web Push para {}: {}",
                    abbreviateEndpoint(subscription.getEndpoint()), ex.getMessage());
            return PushSendStatus.FAILED;
        }
    }

    String buildVapidJwt(String audience) throws Exception {
        ECPublicKey pubKey = decodeUncompressedPublicKey(Base64.getUrlDecoder().decode(vapidPublicKey));
        ECPrivateKey privKey = decodePrivateKey(Base64.getUrlDecoder().decode(vapidPrivateKey));
        Algorithm algorithm = Algorithm.ECDSA256(pubKey, privKey);
        Instant now = Instant.now();
        return JWT.create()
                .withAudience(audience)
                .withExpiresAt(now.plusSeconds(12 * 3600))
                .withSubject(vapidSubject)
                .sign(algorithm);
    }

    byte[] encryptPayload(byte[] plaintext, String uaPublicBase64, String authSecretBase64) throws Exception {
        byte[] uaPublicBytes = Base64.getUrlDecoder().decode(uaPublicBase64);
        byte[] authSecret = Base64.getUrlDecoder().decode(authSecretBase64);

        if (uaPublicBytes.length != 65 || uaPublicBytes[0] != 0x04) {
            throw new IllegalArgumentException("Chave p256dh inválida.");
        }
        if (authSecret.length < 16) {
            throw new IllegalArgumentException("Chave auth inválida.");
        }

        ECPublicKey uaPublicKey = decodeUncompressedPublicKey(uaPublicBytes);

        // Par de chaves efêmero do servidor (P-256)
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("EC");
        keyGen.initialize(p256Spec, SECURE_RANDOM);
        KeyPair ephemeralPair = keyGen.generateKeyPair();
        ECPublicKey asPublicKey = (ECPublicKey) ephemeralPair.getPublic();
        byte[] asPublicBytes = encodeUncompressedPublicKey(asPublicKey);

        KeyAgreement keyAgreement = KeyAgreement.getInstance("ECDH");
        keyAgreement.init(ephemeralPair.getPrivate());
        keyAgreement.doPhase(uaPublicKey, true);
        byte[] ecdhSecret = keyAgreement.generateSecret();

        byte[] salt = new byte[16];
        SECURE_RANDOM.nextBytes(salt);

        // RFC 8291 Section 3.3: derivação de IKM, CEK e NONCE via HKDF-SHA256
        byte[] prkKey = hmacSha256(authSecret, ecdhSecret);
        byte[] keyInfo = concat(WEBPUSH_INFO_PREFIX, uaPublicBytes, asPublicBytes);
        byte[] ikm = hkdfExpand(prkKey, keyInfo, 32);

        byte[] prk = hmacSha256(salt, ikm);
        byte[] cek = hkdfExpand(prk, CEK_INFO, 16);
        byte[] nonce = hkdfExpand(prk, NONCE_INFO, 12);

        // Delimitador de último registro RFC 8188 (0x02)
        byte[] paddedPlaintext = new byte[plaintext.length + 1];
        System.arraycopy(plaintext, 0, paddedPlaintext, 0, plaintext.length);
        paddedPlaintext[plaintext.length] = 0x02;

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        byte[] ciphertext = cipher.doFinal(paddedPlaintext);

        // Cabeçalho RFC 8188: salt(16) || rs(4) || idlen(1) || keyid(65) || ciphertext
        ByteBuffer buffer = ByteBuffer.allocate(16 + 4 + 1 + asPublicBytes.length + ciphertext.length);
        buffer.put(salt);
        buffer.putInt(4096);
        buffer.put((byte) asPublicBytes.length);
        buffer.put(asPublicBytes);
        buffer.put(ciphertext);
        return buffer.array();
    }

    private ECParameterSpec initP256Spec() {
        try {
            AlgorithmParameters params = AlgorithmParameters.getInstance("EC");
            params.init(new ECGenParameterSpec("secp256r1"));
            return params.getParameterSpec(ECParameterSpec.class);
        } catch (Exception ex) {
            throw new IllegalStateException("Curva secp256r1 indisponível", ex);
        }
    }

    private ECPublicKey decodeUncompressedPublicKey(byte[] uncompressed) throws Exception {
        if (uncompressed.length != 65 || uncompressed[0] != 0x04) {
            throw new IllegalArgumentException("Chave pública EC deve ter 65 bytes não comprimidos.");
        }
        byte[] xBytes = Arrays.copyOfRange(uncompressed, 1, 33);
        byte[] yBytes = Arrays.copyOfRange(uncompressed, 33, 65);
        ECPoint point = new ECPoint(new BigInteger(1, xBytes), new BigInteger(1, yBytes));
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, p256Spec));
    }

    private ECPrivateKey decodePrivateKey(byte[] rawPrivate) throws Exception {
        return (ECPrivateKey) KeyFactory.getInstance("EC")
                .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, rawPrivate), p256Spec));
    }

    private static byte[] encodeUncompressedPublicKey(ECPublicKey key) {
        byte[] x = toFixed32(key.getW().getAffineX());
        byte[] y = toFixed32(key.getW().getAffineY());
        byte[] out = new byte[65];
        out[0] = 0x04;
        System.arraycopy(x, 0, out, 1, 32);
        System.arraycopy(y, 0, out, 33, 32);
        return out;
    }

    private static byte[] toFixed32(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length == 32) {
            return bytes;
        }
        byte[] out = new byte[32];
        if (bytes.length > 32) {
            System.arraycopy(bytes, bytes.length - 32, out, 0, 32);
        } else {
            System.arraycopy(bytes, 0, out, 32 - bytes.length, bytes.length);
        }
        return out;
    }

    private static byte[] hmacSha256(byte[] key, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] hkdfExpand(byte[] prk, byte[] info, int length) throws Exception {
        byte[] input = new byte[info.length + 1];
        System.arraycopy(info, 0, input, 0, info.length);
        input[info.length] = 0x01;
        byte[] full = hmacSha256(prk, input);
        return Arrays.copyOf(full, length);
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] p : parts) {
            total += p.length;
        }
        byte[] out = new byte[total];
        int offset = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, offset, p.length);
            offset += p.length;
        }
        return out;
    }

    private static String abbreviateEndpoint(String endpoint) {
        if (endpoint == null) return "";
        return endpoint.length() <= 60 ? endpoint : endpoint.substring(0, 60) + "...";
    }
}
