package com.wesleyey.toEvent.services;

import com.wesleyey.toEvent.models.PushSubscription;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WebPushServiceTest {

    @Test
    void blocksUnsafeOrNonHttpsEndpoints() {
        WebPushService service = new WebPushService("", "", "mailto:test@example.com");

        assertFalse(service.isAllowedPushEndpoint(null));
        assertFalse(service.isAllowedPushEndpoint("http://fcm.googleapis.com/fcm/send/123"));
        assertFalse(service.isAllowedPushEndpoint("https://localhost/push"));
        assertFalse(service.isAllowedPushEndpoint("https://127.0.0.1/push"));
        assertFalse(service.isAllowedPushEndpoint("https://169.254.169.254/latest/meta-data"));
        assertFalse(service.isAllowedPushEndpoint("https://10.0.0.5/push"));
    }

    @Test
    void simulatesPushWhenVapidKeysAreNotConfigured() {
        WebPushService service = new WebPushService("", "", "mailto:test@example.com");
        PushSubscription sub = new PushSubscription("u1", "https://fcm.googleapis.com/fcm/send/abc", "p", "a", "UA");

        assertFalse(service.isConfigured());
        assertEquals(WebPushService.PushSendStatus.SIMULATED, service.sendNotification(sub, Map.of("title", "Teste")));
    }

    @Test
    void buildsValidVapidJwtAndAes128GcmPayload() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));

        KeyPair vapidPair = kpg.generateKeyPair();
        String vapidPub = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(toUncompressed((ECPublicKey) vapidPair.getPublic()));
        String vapidPriv = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(toFixed32(((ECPrivateKey) vapidPair.getPrivate()).getS()));

        KeyPair uaPair = kpg.generateKeyPair();
        String uaPub = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(toUncompressed((ECPublicKey) uaPair.getPublic()));
        byte[] authSecret = new byte[16];
        new SecureRandom().nextBytes(authSecret);
        String authBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(authSecret);

        WebPushService service = new WebPushService(vapidPub, vapidPriv, "mailto:contato@toevent.app");
        assertTrue(service.isConfigured());

        String jwt = service.buildVapidJwt("https://fcm.googleapis.com");
        assertEquals(3, jwt.split("\\.").length);

        byte[] plaintext = "{\"title\":\"Evento\"}".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = service.encryptPayload(plaintext, uaPub, authBase64);

        // salt(16) + rs(4) + idlen(1) + keyid(65) + ciphertext(> plaintext)
        assertTrue(encrypted.length > 86 + plaintext.length);
        ByteBuffer buf = ByteBuffer.wrap(encrypted);
        buf.position(16);
        assertEquals(4096, buf.getInt());
        assertEquals(65, buf.get() & 0xFF);
        assertEquals(0x04, buf.get());
    }

    private static byte[] toUncompressed(ECPublicKey key) {
        byte[] x = toFixed32(key.getW().getAffineX());
        byte[] y = toFixed32(key.getW().getAffineY());
        byte[] out = new byte[65];
        out[0] = 0x04;
        System.arraycopy(x, 0, out, 1, 32);
        System.arraycopy(y, 0, out, 33, 32);
        return out;
    }

    private static byte[] toFixed32(BigInteger value) {
        byte[] raw = value.toByteArray();
        if (raw.length == 32) return raw;
        byte[] out = new byte[32];
        if (raw.length > 32) {
            System.arraycopy(raw, raw.length - 32, out, 0, 32);
        } else {
            System.arraycopy(raw, 0, out, 32 - raw.length, raw.length);
        }
        return out;
    }
}
