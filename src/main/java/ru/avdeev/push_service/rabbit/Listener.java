package ru.avdeev.push_service.rabbit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import ru.avdeev.push_service.dto.Message;
import ru.avdeev.push_service.service.WebPushService;

@RequiredArgsConstructor
@Component
@Slf4j
public class Listener {

    private final WebPushService webPushService;

    @RabbitListener(queues = "${rabbitmq.queue.name}")
    public void receiveMessage(Message message) {
        log.info("Получено сообщение из очереди: " + message);
        webPushService.sendNotification(message);

    }
}
