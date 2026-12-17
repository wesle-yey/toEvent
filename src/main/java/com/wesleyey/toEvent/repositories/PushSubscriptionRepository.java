package com.wesleyey.toEvent.repositories;

import com.wesleyey.toEvent.models.PushSubscription;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PushSubscriptionRepository extends MongoRepository<PushSubscription, String> {

    List<PushSubscription> findByUserIdAndActiveTrue(String userId);

    long countByUserIdAndActiveTrue(String userId);

    Optional<PushSubscription> findByEndpoint(String endpoint);

    void deleteByEndpointAndUserId(String endpoint, String userId);

    void deleteByUserId(String userId);
}
