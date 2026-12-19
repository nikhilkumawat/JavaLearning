package com.example.twitter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Thread-safe in-memory Twitter supporting {@code createUser}, {@code postTweet},
 * {@code getNewsFeed}, {@code follow}, and {@code unfollow}.
 *
 * <p>Uses a pull-based k-way merge with a max-heap across per-user linked lists of tweets:
 * {@code getNewsFeed} runs in {@code O(F log F + K log F)} where {@code F} is the followee count
 * and {@code K = 10}.
 */
public class InMemoryTwitter {

    public static final int DEFAULT_FEED_LIMIT = 10;

    private static final class TweetNode {
        final int tweetId;
        final long sequence;
        final TweetNode next;

        TweetNode(int tweetId, long sequence, TweetNode next) {
            this.tweetId = tweetId;
            this.sequence = sequence;
            this.next = next;
        }
    }

    private static final class User {
        final Set<Integer> followees = new HashSet<>();
        TweetNode head; // most recent tweet first
    }

    private final Map<Integer, User> users = new HashMap<>();
    private final AtomicLong clock = new AtomicLong(0);
    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();
    private final int feedLimit;

    public InMemoryTwitter() {
        this(DEFAULT_FEED_LIMIT);
    }

    public InMemoryTwitter(int feedLimit) {
        if (feedLimit <= 0) {
            throw new IllegalArgumentException("feedLimit must be positive, got: " + feedLimit);
        }
        this.feedLimit = feedLimit;
    }

    public void createUser(int userId) {
        rwLock.writeLock().lock();
        try {
            if (users.containsKey(userId)) {
                throw new IllegalArgumentException("User already exists: " + userId);
            }
            users.put(userId, new User());
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public void postTweet(int userId, int tweetId) {
        rwLock.writeLock().lock();
        try {
            User user = requireUser(userId);
            user.head = new TweetNode(tweetId, clock.incrementAndGet(), user.head);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public List<Integer> getNewsFeed(int userId) {
        rwLock.readLock().lock();
        try {
            User user = requireUser(userId);
            PriorityQueue<TweetNode> maxHeap = new PriorityQueue<>(
                    Comparator.comparingLong((TweetNode t) -> t.sequence).reversed());

            if (user.head != null) {
                maxHeap.offer(user.head);
            }
            for (int followeeId : user.followees) {
                User followee = users.get(followeeId);
                if (followee != null && followee.head != null) {
                    maxHeap.offer(followee.head);
                }
            }

            List<Integer> feed = new ArrayList<>(feedLimit);
            while (!maxHeap.isEmpty() && feed.size() < feedLimit) {
                TweetNode newest = maxHeap.poll();
                feed.add(newest.tweetId);
                if (newest.next != null) {
                    maxHeap.offer(newest.next);
                }
            }
            return feed;
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public void follow(int followerId, int followeeId) {
        rwLock.writeLock().lock();
        try {
            User follower = requireUser(followerId);
            requireUser(followeeId);
            if (followerId == followeeId) {
                return;
            }
            follower.followees.add(followeeId);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public void unfollow(int followerId, int followeeId) {
        rwLock.writeLock().lock();
        try {
            User follower = requireUser(followerId);
            requireUser(followeeId);
            if (followerId == followeeId) {
                return;
            }
            follower.followees.remove(followeeId);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public boolean userExists(int userId) {
        rwLock.readLock().lock();
        try {
            return users.containsKey(userId);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    private User requireUser(int userId) {
        User user = users.get(userId);
        if (user == null) {
            throw new IllegalArgumentException("User does not exist: " + userId);
        }
        return user;
    }
}
