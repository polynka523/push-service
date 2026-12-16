package ru.avdeev.push_service.controller;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.Subscription;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ru.avdeev.push_service.dto.SubRequest;
import ru.avdeev.push_service.service.WebPushService;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/subscriptions")
public class SubscriptionController {

    private final WebPushService webPushService;

    @PostMapping
    public ResponseEntity<Void> subscribe(@RequestBody SubRequest request) {
        log.info("Received subscription request: source={}, eventType={}, endpoint={}",
                request.source(),
                request.eventType(),
                request.subscription() != null ? request.subscription().endpoint() : null);

        if (request.subscription() == null
                || request.subscription().keys() == null
                || request.subscription().keys().p256dh() == null
                || request.subscription().keys().auth() == null) {
            log.warn("Invalid subscription payload: keys missing");
            return ResponseEntity.badRequest().build();
        }

        // Просто передаем DTO дальше в сервис
        webPushService.subscribe(request);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> unsubscribe(@RequestParam String endpoint) {
        webPushService.unsubscribe(endpoint);
        return ResponseEntity.ok().build();
    }




}
