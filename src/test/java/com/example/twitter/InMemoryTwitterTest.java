package com.example.twitter;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InMemoryTwitterTest {

    @Test
    void supportsCreatePostFollowFeedAndUnfollow() {
        InMemoryTwitter twitter = new InMemoryTwitter();
        twitter.createUser(1);
        twitter.createUser(2);

        twitter.postTweet(1, 5);
        assertEquals(List.of(5), twitter.getNewsFeed(1));

        twitter.follow(1, 2);
        twitter.postTweet(2, 6);
        assertEquals(List.of(6, 5), twitter.getNewsFeed(1));

        twitter.unfollow(1, 2);
        assertEquals(List.of(5), twitter.getNewsFeed(1));
    }

    @Test
    void limitsFeedToTenMostRecentTweetsAcrossFollowees() {
        InMemoryTwitter twitter = new InMemoryTwitter();
        twitter.createUser(1);
        twitter.createUser(2);
        twitter.createUser(3);
        twitter.follow(1, 2);
        twitter.follow(1, 3);

        for (int i = 1; i <= 15; i++) {
            int author = (i % 3) + 1;
            twitter.postTweet(author, i * 10);
        }

        List<Integer> feed = twitter.getNewsFeed(1);
        assertEquals(10, feed.size());
        assertEquals(List.of(150, 140, 130, 120, 110, 100, 90, 80, 70, 60), feed);
    }

    @Test
    void handlesSelfFollowDuplicatesAndUnknownUsers() {
        InMemoryTwitter twitter = new InMemoryTwitter();
        twitter.createUser(1);
        assertThrows(IllegalArgumentException.class, () -> twitter.createUser(1));
        assertThrows(IllegalArgumentException.class, () -> twitter.postTweet(99, 1));
        assertThrows(IllegalArgumentException.class, () -> twitter.getNewsFeed(99));

        twitter.postTweet(1, 10);
        twitter.follow(1, 1);
        twitter.unfollow(1, 1);
        assertEquals(List.of(10), twitter.getNewsFeed(1));
    }
}
