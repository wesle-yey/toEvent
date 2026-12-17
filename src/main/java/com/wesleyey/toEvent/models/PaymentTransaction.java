package com.wesleyey.toEvent.models;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@NoArgsConstructor
@Document(collection = "payment_transactions")
public class PaymentTransaction {

    @Id
    private String id;

    @Indexed
    private String userId;

    private String provider;

    private String paymentMethod;

    private String planCode;

    private int amountCents;

    private String currency;

    private String status;

    @Indexed
    private String externalSessionId;

    private String externalPaymentId;

    private String externalSubscriptionId;

    private String checkoutUrl;

    private String pixQrCode;

    private String pixQrCodeBase64;

    private Instant createdAt;

    private Instant paidAt;
}
