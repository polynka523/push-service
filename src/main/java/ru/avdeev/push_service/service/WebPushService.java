package ru.avdeev.push_service.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.avdeev.push_service.dto.Message;
import ru.avdeev.push_service.dto.SubRequest;
import ru.avdeev.push_service.entity.PushSubscription;
import ru.avdeev.push_service.repository.PushSubscriptionRepository;
import tools.jackson.databind.ObjectMapper;

import java.security.GeneralSecurityException;
import java.security.Security;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class WebPushService {

    @Value("${vapid.public-key}")
    private String publicKey;
    @Value("${vapid.private-key}")
    private String privateKey;

    private final ObjectMapper objectMapper;
    private final PushSubscriptionRepository repository; // <-- Внедрили репозиторий

    private PushService pushService;
    private CloseableHttpClient httpClient;

    @PostConstruct
    public void init() throws GeneralSecurityException {
        Security.addProvider(new BouncyCastleProvider());
        pushService = new PushService(publicKey, privateKey);
        httpClient = HttpClients.createDefault();
    }

    @Transactional
    public void subscribe(SubRequest request) {
        var sub = request.subscription();
        // Вызываем нативный UPSERT из репозитория
        repository.upsert(
                sub.endpoint(),
                sub.keys().p256dh(),
                sub.keys().auth(),
                sub.expirationTime(),
                null // userId появится, когда будет Keycloak
        );
        log.info("Подписка сохранена в БД: endpoint={}", sub.endpoint());
    }

    @Transactional
    public void unsubscribe(String endpoint) {
        repository.deleteByEndpoint(endpoint);
        log.info("Подписка удалена из БД: endpoint={}", endpoint);
    }

    public void sendNotification(Message msg) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(msg);
        } catch (Exception e) {
            log.error("Не удалось сериализовать сообщение: {}", e.getMessage(), e);
            return;
        }

        // Читаем все подписки из БД
        List<PushSubscription> subscriptions = repository.findAll();
        log.info("Начинаем рассылку для {} подписчиков", subscriptions.size());

        for (PushSubscription entity : subscriptions) {
            try {
                // Мапим нашу сущность в объект библиотеки web-push
                var libSub = new nl.martijndwars.webpush.Subscription(
                        entity.getEndpoint(),
                        new nl.martijndwars.webpush.Subscription.Keys(
                                entity.getP256dh(),
                                entity.getAuth()
                        )
                );
                Notification notification = new Notification(libSub, payload);

                HttpPost request = pushService.preparePost(notification, Encoding.AES128GCM);
                request.removeHeaders("Crypto-Key");

                try (CloseableHttpResponse response = httpClient.execute(request)) {
                    int status = response.getStatusLine().getStatusCode();
                    String body = response.getEntity() != null
                            ? EntityUtils.toString(response.getEntity())
                            : "";

                    if (status >= 200 && status < 300) {
                        log.info("Уведомление отправлено (HTTP {})", status);
                    } else if (status == 410 || status == 404) {
                        // 410 Gone / 404 Not Found — подписка умерла (юзер отписался в браузере)
                        log.info("Подписка протухла (HTTP {}), удаляем endpoint={}", status, entity.getEndpoint());
                        repository.deleteByEndpoint(entity.getEndpoint());
                    } else {
                        log.warn("Push-сервис ответил HTTP {}: {}", status, body);
                    }
                }
            } catch (Exception e) {
                log.error("Не удалось отправить уведомление на {}: {}", entity.getEndpoint(), e.getMessage(), e);
            }
        }
    }
}