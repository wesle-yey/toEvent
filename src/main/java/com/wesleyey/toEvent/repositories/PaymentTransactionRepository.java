package com.wesleyey.toEvent.repositories;

import com.wesleyey.toEvent.models.PaymentTransaction;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentTransactionRepository extends MongoRepository<PaymentTransaction, String> {

    List<PaymentTransaction> findByUserIdOrderByCreatedAtDesc(String userId);

    Optional<PaymentTransaction> findByExternalSessionId(String externalSessionId);

    Optional<PaymentTransaction> findByExternalPaymentId(String externalPaymentId);

    void deleteByUserId(String userId);
}
