package com.wesleyey.toEvent.models;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@NoArgsConstructor
@Document(collection = "push_subscriptions")
public class PushSubscription {

    @Id
    private String id;

    @Indexed
    private String userId;

    @Indexed(unique = true)
    private String endpoint;

    private String p256dh;

    private String auth;

    private String userAgent;

    private boolean active = true;

    private Instant createdAt;

    private Instant lastUsedAt;

    public PushSubscription(String userId, String endpoint, String p256dh, String auth, String userAgent) {
        this.userId = userId;
        this.endpoint = endpoint;
        this.p256dh = p256dh;
        this.auth = auth;
        this.userAgent = userAgent;
        this.active = true;
        this.createdAt = Instant.now();
    }
}
