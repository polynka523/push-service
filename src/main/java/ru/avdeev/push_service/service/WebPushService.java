package ru.avdeev.push_service.service;


import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Subscription;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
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
    private CloseableHttpClient httpClient;
    private List<Subscription> subscriptions = new ArrayList<>();

    @PostConstruct
    public void init() throws GeneralSecurityException {
        Security.addProvider(new BouncyCastleProvider());
        pushService = new PushService(publicKey, privateKey);
        httpClient = HttpClients.createDefault();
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

    public void sendNotification(Message msg) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(msg);
        } catch (Exception e) {
            log.error("Не удалось сериализовать сообщение: {}", e.getMessage(), e);
            return;
        }

        for (Subscription subscription : subscriptions) {
            try {
                Notification notification = new Notification(subscription, payload);

                // FCM принимает только современный aes128gcm. Режим по умолчанию (aesgcm)
                // вместе с Crypto-Key с padding отклоняется с HTTP 403, поэтому
                // используем aes128gcm и убираем лишний заголовок: VAPID-ключ уже
                // передаётся в Authorization: vapid t=..., k=...
                HttpPost request = pushService.preparePost(notification, Encoding.AES128GCM);
                request.removeHeaders("Crypto-Key");

                try (CloseableHttpResponse response = httpClient.execute(request)) {
                    int status = response.getStatusLine().getStatusCode();
                    String body = response.getEntity() != null
                            ? EntityUtils.toString(response.getEntity())
                            : "";

                    if (status >= 200 && status < 300) {
                        log.info("Уведомление отправлено (HTTP {})", status);
                    } else {
                        log.warn("Push-сервис ответил HTTP {}: {}", status, body);
                    }
                }
            } catch (Exception e) {
                log.error("Не удалось отправить уведомление: {}", e.getMessage(), e);
            }
        }
    }
}
