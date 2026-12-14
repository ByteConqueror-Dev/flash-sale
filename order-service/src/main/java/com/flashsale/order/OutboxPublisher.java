package com.flashsale.order;

import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Moves outbox rows to Kafka. Delivery is at least once, so the consumer must be idempotent. */
@Component
public class OutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;

    public OutboxPublisher(OutboxRepository outbox, KafkaTemplate<String, String> kafka) {
        this.outbox = outbox;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelay = 200)
    void publish() {
        var batch = outbox.findTop200BySentAtIsNullOrderById();
        var sends = batch.stream().map(m -> {
            String id = String.valueOf(m.getOrderId());
            return kafka.send(KafkaConfig.ORDERS, id, id);
        }).toList();

        for (int i = 0; i < batch.size(); i++) {
            try {
                sends.get(i).get(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("Kafka send failed, will retry: {}", e.getMessage());
                return;
            }
            batch.get(i).markSent();
            outbox.save(batch.get(i));
        }
    }
}
