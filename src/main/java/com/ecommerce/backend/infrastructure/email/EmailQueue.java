package com.ecommerce.backend.infrastructure.email;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.CustomizableThreadFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bellek içi e-posta kuyruğu: istek SMTP sunucusunu beklemez, gönderim hatası cevabı değiştirmez. Kodlar düz metin
 * saklanmasın diye kalıcı değildir; uygulama kapanırsa bekleyen kodlar kaybolur ve kullanıcı yeni kod ister.
 */
@Component
@Slf4j
public class EmailQueue {

    private static final int CAPACITY = 1000;
    private static final int THREADS = 2;
    private static final int SHUTDOWN_WAIT_SECONDS = 10;
    private static final List<Duration> RETRY_DELAYS =
            List.of(Duration.ofSeconds(2), Duration.ofSeconds(10), Duration.ofSeconds(30));

    private final EmailSender sender;
    private final int capacity;
    private final List<Duration> retryDelays;
    private final AtomicInteger pending = new AtomicInteger();
    private final ScheduledExecutorService executor =
            Executors.newScheduledThreadPool(THREADS, new CustomizableThreadFactory("Email-"));

    @Autowired
    public EmailQueue(EmailSender sender) {
        this(sender, CAPACITY, RETRY_DELAYS);
    }

    EmailQueue(EmailSender sender, int capacity, List<Duration> retryDelays) {
        this.sender = sender;
        this.capacity = capacity;
        this.retryDelays = retryDelays;
    }

    public boolean canDeliver() {
        return sender.canDeliver();
    }

    /** Beklemez ve hata fırlatmaz; kuyruk doluysa mesaj atılır ve loglanır. */
    public void enqueue(EmailMessage message) {
        if (pending.incrementAndGet() > capacity) {
            pending.decrementAndGet();
            log.error("E-posta kuyruğu dolu ({}); mesaj atıldı. Subject={}", capacity, message.subject());
            return;
        }
        schedule(message, 0, Duration.ZERO);
    }

    private void schedule(EmailMessage message, int failedAttempts, Duration delay) {
        try {
            executor.schedule(() -> deliver(message, failedAttempts), delay.toMillis(), TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException e) {
            pending.decrementAndGet();
            log.warn("Uygulama kapanıyor; e-posta gönderilmedi. Subject={}", message.subject());
        }
    }

    private void deliver(EmailMessage message, int failedAttempts) {
        try {
            sender.send(message);
        } catch (RuntimeException e) {
            if (failedAttempts < retryDelays.size()) {
                log.warn("E-posta gönderilemedi, yeniden denenecek ({}). Subject={} Hata={}", failedAttempts + 1,
                        message.subject(), e.toString());
                schedule(message, failedAttempts + 1, retryDelays.get(failedAttempts));
                return;
            }
            log.error("E-posta {} denemede gönderilemedi. Subject={}", failedAttempts + 1, message.subject(), e);
        }
        pending.decrementAndGet();
    }

    @PreDestroy
    void shutdown() throws InterruptedException {
        executor.shutdown();
        if (!executor.awaitTermination(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)) {
            executor.shutdownNow();
        }
    }
}
