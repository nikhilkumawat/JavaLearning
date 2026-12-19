package com.example.pullqueue;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PullMessageQueueTest {

    @Test
    void supportsIndependentConsumerGroupsAndSeek() {
        PullMessageQueue mq = new PullMessageQueue();
        mq.createTopic("orders");
        mq.subscribe("orders", "billing");
        mq.subscribe("orders", "analytics");

        assertEquals(0L, mq.publish("orders", "order-1"));
        assertEquals(1L, mq.publish("orders", "order-2"));

        assertEquals("order-1", mq.pull("orders", "billing").orElseThrow().payload());
        assertEquals("order-2", mq.pull("orders", "billing").orElseThrow().payload());
        assertTrue(mq.pull("orders", "billing").isEmpty());

        // Independent group still sees all messages
        List<PullMessageQueue.Message> batch = mq.pullBatch("orders", "analytics", 10);
        assertEquals(2, batch.size());

        mq.ack("orders", "billing", 1L);
        assertEquals(1L, mq.getLastAckedOffset("orders", "billing"));

        // Seek replays from offset 0
        mq.seek("orders", "billing", 0L);
        assertEquals("order-1", mq.pull("orders", "billing").orElseThrow().payload());
    }

    @Test
    void multiplePublishersAndCompetingConsumersNeverDuplicateWithinGroup() throws Exception {
        PullMessageQueue mq = new PullMessageQueue();
        mq.createTopic("events");
        mq.subscribe("events", "workers");

        int publishers = 3;
        int perPublisher = 50;
        int total = publishers * perPublisher;
        CountDownLatch pubDone = new CountDownLatch(publishers);
        Set<String> received = Collections.synchronizedSet(new HashSet<>());
        CountDownLatch subDone = new CountDownLatch(3);

        for (int p = 0; p < publishers; p++) {
            final int pid = p;
            new Thread(() -> {
                for (int i = 0; i < perPublisher; i++) {
                    mq.publish("events", "p" + pid + "-" + i);
                }
                pubDone.countDown();
            }).start();
        }

        for (int c = 0; c < 3; c++) {
            new Thread(() -> {
                try {
                    while (received.size() < total) {
                        Optional<PullMessageQueue.Message> msg = mq.pull("events", "workers", 50, TimeUnit.MILLISECONDS);
                        msg.ifPresent(m -> assertTrue(received.add(m.payload()), "Duplicate delivery: " + m.payload()));
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    subDone.countDown();
                }
            }).start();
        }

        assertTrue(pubDone.await(5, TimeUnit.SECONDS));
        assertTrue(subDone.await(5, TimeUnit.SECONDS));
        assertEquals(total, received.size());
    }
}
