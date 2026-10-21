package ru.avdeev.push_service.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record SubRequest(
        String source,
                         String eventType,
                         SubscriptionPayload subscription
) {
    public record SubscriptionPayload(
            String endpoint,
            @JsonProperty("expirationTime") Long expirationTime,
            Keys keys
    ) {
    }

    public record Keys(
            String p256dh,
            String auth
    ) {
    }
}


