package ru.avdeev.push_service.service;


import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Subscription;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.avdeev.push_service.dto.Message;
import tools.jackson.databind.ObjectMapper;

import java.security.GeneralSecurityException;
import java.security.Security;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class WebPushService {
    @Value("${vapid.public-key}")
    private String publicKey;
    @Value("${vapid.private-key}")
    private String privateKey;

    private final ObjectMapper objectMapper;

    private PushService pushService;
    private List<Subscription> subscriptions = new ArrayList<>();
    @PostConstruct
    public void init() throws GeneralSecurityException {
        Security.addProvider(new BouncyCastleProvider());
        pushService = new PushService(publicKey,privateKey);
    }

    public void subscribe(Subscription subscription) {
        subscriptions.add(subscription);
        log.info("подписка оформлена" + subscription.endpoint);
    }

    public void unsubscribe(String endpoint) {
        subscriptions = subscriptions.stream()
                .filter(s -> !endpoint.equals(s.endpoint))
                .collect(Collectors.toList());
    }

    public void sendNotification (Message msg) {
        for (Subscription subscription : subscriptions) {
            try {
                String payload = objectMapper.writeValueAsString(msg);
                Notification notification = new Notification(subscription, payload);
                pushService.send(notification);
                log.info("Уведомление отправлено");
            } catch (Exception e) {
                log.info(e.getMessage());
            }
        }
    }
}
