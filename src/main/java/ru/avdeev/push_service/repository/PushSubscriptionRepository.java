package ru.avdeev.push_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import ru.avdeev.push_service.entity.PushSubscription;

import java.util.UUID;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, UUID> {

    @Transactional
    void deleteByEndpoint(String endpoint);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query(value = """
        INSERT INTO push_subscriptions (id, endpoint, p256dh, auth, expiration_time, user_id, created_at, updated_at)
        VALUES (gen_random_uuid(), :endpoint, :p256dh, :auth, :expirationTime, :userId, now(), now())
        ON CONFLICT (endpoint) DO UPDATE SET
            p256dh          = EXCLUDED.p256dh,
            auth            = EXCLUDED.auth,
            expiration_time = EXCLUDED.expiration_time,
            user_id         = COALESCE(EXCLUDED.user_id, push_subscriptions.user_id),
            updated_at      = now()
        """, nativeQuery = true)
    void upsert(
            @Param("endpoint") String endpoint,
            @Param("p256dh") String p256dh,
            @Param("auth") String auth,
            @Param("expirationTime") Long expirationTime,
            @Param("userId") String userId
    );
}