package com.ecommerce.backend.infrastructure.email;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.mail.MailSendException;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class EmailQueueTest {

    private static final EmailMessage REJECTED = new EmailMessage("reddedilen@example.com", "konu", "metin");
    private static final EmailMessage OTHER = new EmailMessage("diger@example.com", "konu", "metin");

    private final EmailSender sender = mock(EmailSender.class);
    private EmailQueue queue;

    @AfterEach
    void stop() throws InterruptedException {
        queue.shutdown();
    }

    @Test
    void failedMailIsRetriedWithoutDelayingOthers() {
        queue = new EmailQueue(sender, 10, List.of(Duration.ofMillis(300)));
        doThrow(new MailSendException("geçici hata")).doNothing().when(sender).send(REJECTED);
        doNothing().when(sender).send(OTHER);

        queue.enqueue(REJECTED);
        verify(sender, timeout(2_000)).send(REJECTED);
        queue.enqueue(OTHER);

        verify(sender, timeout(2_000).times(2)).send(REJECTED);
        InOrder order = inOrder(sender);
        order.verify(sender).send(REJECTED);
        order.verify(sender).send(OTHER);
        order.verify(sender).send(REJECTED);
    }

    @Test
    void givesUpAfterTheLastRetry() {
        queue = new EmailQueue(sender, 10, List.of(Duration.ofMillis(10), Duration.ofMillis(10)));
        doThrow(new MailSendException("kalıcı hata")).when(sender).send(any());

        queue.enqueue(REJECTED);

        verify(sender, after(500).times(3)).send(REJECTED);
    }

    @Test
    void fullQueueDropsTheMailInsteadOfFailingTheRequest() {
        CountDownLatch release = new CountDownLatch(1);
        queue = new EmailQueue(sender, 1, List.of());
        doAnswer(invocation -> release.await(5, TimeUnit.SECONDS)).when(sender).send(REJECTED);

        queue.enqueue(REJECTED);
        queue.enqueue(OTHER);
        release.countDown();

        verify(sender, timeout(2_000).times(1)).send(REJECTED);
        verify(sender, never()).send(OTHER);
    }
}
