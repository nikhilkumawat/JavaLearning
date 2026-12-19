# In-Memory Twitter Notes

![In-Memory Twitter — Pull-Based K-Way Feed Merge](./twitter-infographic.svg)

**Package:** `com.example.twitter`  
**Code:** `InMemoryTwitter.java`  
**Tests:** `src/test/java/com/example/twitter/InMemoryTwitterTest.java`

## Problem
Build a thread-safe in-memory Twitter service with these operations:
- `createUser(userId)`
- `postTweet(userId, tweetId)`
- `getNewsFeed(userId)` (up to 10 newest tweets from the user and followed users)
- `follow(followerId, followeeId)`
- `unfollow(followerId, followeeId)`

## How to solve it
1. **Store each user's tweets as a linked list (newest at `head`).**
   - `postTweet` prepends a new `TweetNode` in **O(1)**.
   - Assign each tweet a monotonic `sequence` from `AtomicLong` so ordering is exact even within the same millisecond.
2. **Build `getNewsFeed` with a pull-based k-way merge.**
   - Push the `head` tweet of the user and each followee into a max-heap ordered by `sequence`.
   - Poll the newest tweet, add it to the feed, and push its `.next` node into the heap.
   - Stop when the feed has `10` tweets or the heap is empty.
3. **Protect shared state with `ReentrantReadWriteLock`.**
   - Multiple `getNewsFeed` calls can read in parallel.
   - Writes (`createUser`, `postTweet`, `follow`, `unfollow`) take the write lock.
4. **Handle edge cases.**
   - Ignore self-follow and self-unfollow.
   - Reject duplicate users and unknown user IDs.

## Complexity
- `postTweet`, `follow`, `unfollow`: **O(1)**
- `getNewsFeed`: **O(F log F + K log F)** where `F` is followee count and `K = 10`

## Scale note
In a large real system, regular users use **push (fan-out on write)** to inbox caches, while celebrity accounts use **pull (fan-out on read)** like this k-way merge.
