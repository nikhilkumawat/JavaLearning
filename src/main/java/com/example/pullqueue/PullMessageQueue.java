package com.example.pullqueue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe, in-memory pull-based message queue supporting multiple publishers
 * and multiple consumers.
 *
 * <ul>
 *   <li>Each topic stores an append-only log of {@link Message} items with monotonic offsets.</li>
 *   <li>Different <strong>consumer groups</strong> each read every message independently.</li>
 *   <li>Multiple consumers inside the <strong>same group</strong> pull disjoint messages (competing consumers).</li>
 *   <li>Supports non-blocking {@code pull}, timed {@code pull}, {@code pullBatch}, {@code ack}, and {@code seek}.</li>
 * </ul>
 */
public class PullMessageQueue {

    public record Message(long offset, String topic, String payload, long timestampMillis) {
    }

    private static final class GroupCursor {
        long nextOffset;
        long lastAckedOffset = -1;
    }

    private static final class TopicLog {
        final String name;
        final ReentrantLock lock = new ReentrantLock();
        final Condition messageAvailable = lock.newCondition();
        final List<Message> messages = new ArrayList<>();
        final Map<String, GroupCursor> groups = new HashMap<>();

        TopicLog(String name) {
            this.name = name;
        }
    }

    private final Map<String, TopicLog> topics = new HashMap<>();
    private final ReentrantLock registryLock = new ReentrantLock();

    public void createTopic(String topic) {
        validateName(topic, "topic");
        registryLock.lock();
        try {
            if (topics.containsKey(topic)) {
                throw new IllegalArgumentException("Topic already exists: " + topic);
            }
            topics.put(topic, new TopicLog(topic));
        } finally {
            registryLock.unlock();
        }
    }

    public void subscribe(String topic, String consumerGroup) {
        validateName(consumerGroup, "consumerGroup");
        TopicLog log = requireTopic(topic);
        log.lock.lock();
        try {
            log.groups.computeIfAbsent(consumerGroup, k -> new GroupCursor());
        } finally {
            log.lock.unlock();
        }
    }

    public long publish(String topic, String payload) {
        Objects.requireNonNull(payload, "payload must not be null");
        TopicLog log = requireTopic(topic);
        log.lock.lock();
        try {
            long offset = log.messages.size();
            log.messages.add(new Message(offset, log.name, payload, System.currentTimeMillis()));
            log.messageAvailable.signalAll();
            return offset;
        } finally {
            log.lock.unlock();
        }
    }

    public Optional<Message> pull(String topic, String consumerGroup) {
        TopicLog log = requireTopic(topic);
        log.lock.lock();
        try {
            GroupCursor cursor = requireGroup(log, consumerGroup);
            if (cursor.nextOffset >= log.messages.size()) {
                return Optional.empty();
            }
            Message msg = log.messages.get((int) cursor.nextOffset);
            cursor.nextOffset++;
            return Optional.of(msg);
        } finally {
            log.lock.unlock();
        }
    }

    public Optional<Message> pull(String topic, String consumerGroup, long timeout, TimeUnit unit)
            throws InterruptedException {
        Objects.requireNonNull(unit, "unit must not be null");
        long nanos = unit.toNanos(timeout);
        TopicLog log = requireTopic(topic);
        log.lock.lockInterruptibly();
        try {
            GroupCursor cursor = requireGroup(log, consumerGroup);
            while (cursor.nextOffset >= log.messages.size()) {
                if (nanos <= 0L) {
                    return Optional.empty();
                }
                nanos = log.messageAvailable.awaitNanos(nanos);
            }
            Message msg = log.messages.get((int) cursor.nextOffset);
            cursor.nextOffset++;
            return Optional.of(msg);
        } finally {
            log.lock.unlock();
        }
    }

    public List<Message> pullBatch(String topic, String consumerGroup, int maxMessages) {
        if (maxMessages <= 0) {
            throw new IllegalArgumentException("maxMessages must be positive, got: " + maxMessages);
        }
        TopicLog log = requireTopic(topic);
        log.lock.lock();
        try {
            GroupCursor cursor = requireGroup(log, consumerGroup);
            int available = log.messages.size() - (int) cursor.nextOffset;
            if (available <= 0) {
                return List.of();
            }
            int take = Math.min(available, maxMessages);
            List<Message> batch = new ArrayList<>(take);
            for (int i = 0; i < take; i++) {
                batch.add(log.messages.get((int) cursor.nextOffset++));
            }
            return batch;
        } finally {
            log.lock.unlock();
        }
    }

    public void ack(String topic, String consumerGroup, long offset) {
        TopicLog log = requireTopic(topic);
        log.lock.lock();
        try {
            GroupCursor cursor = requireGroup(log, consumerGroup);
            if (offset < 0 || offset >= log.messages.size()) {
                throw new IllegalArgumentException("Invalid offset " + offset + " for topic '" + topic + "'");
            }
            if (offset > cursor.lastAckedOffset) {
                cursor.lastAckedOffset = offset;
            }
        } finally {
            log.lock.unlock();
        }
    }

    public long getLastAckedOffset(String topic, String consumerGroup) {
        TopicLog log = requireTopic(topic);
        log.lock.lock();
        try {
            return requireGroup(log, consumerGroup).lastAckedOffset;
        } finally {
            log.lock.unlock();
        }
    }

    public void seek(String topic, String consumerGroup, long offset) {
        TopicLog log = requireTopic(topic);
        log.lock.lock();
        try {
            GroupCursor cursor = requireGroup(log, consumerGroup);
            if (offset < 0 || offset > log.messages.size()) {
                throw new IllegalArgumentException("Seek offset out of range: " + offset);
            }
            cursor.nextOffset = offset;
        } finally {
            log.lock.unlock();
        }
    }

    public int messageCount(String topic) {
        TopicLog log = requireTopic(topic);
        log.lock.lock();
        try {
            return log.messages.size();
        } finally {
            log.lock.unlock();
        }
    }

    private TopicLog requireTopic(String topic) {
        validateName(topic, "topic");
        registryLock.lock();
        try {
            TopicLog log = topics.get(topic);
            if (log == null) {
                throw new IllegalArgumentException("Topic does not exist: " + topic);
            }
            return log;
        } finally {
            registryLock.unlock();
        }
    }

    private static GroupCursor requireGroup(TopicLog log, String consumerGroup) {
        validateName(consumerGroup, "consumerGroup");
        GroupCursor cursor = log.groups.get(consumerGroup);
        if (cursor == null) {
            throw new IllegalArgumentException(
                    "Consumer group '" + consumerGroup + "' is not subscribed to topic '" + log.name + "'");
        }
        return cursor;
    }

    private static void validateName(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " must not be null or blank");
        }
    }
}
