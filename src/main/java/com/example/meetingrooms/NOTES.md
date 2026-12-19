# Minimum Meeting Rooms Variant Notes

![Minimum Meeting Rooms — Sweep Line & Cooldown Buffer](./meeting-rooms-infographic.svg)

**Package:** `com.example.meetingrooms`  
**Code:** `MeetingRoomScheduler.java`  
**Tests:** `src/test/java/com/example/meetingrooms/MeetingRoomSchedulerTest.java`

## Problem
Find the minimum number of meeting rooms required. Then assign each meeting to a room number while honoring an optional `cooldownMinutes` cleaning buffer.

## How to solve it
1. **Count-only variant (`minMeetingRooms`) — sweep line.**
   - Split intervals into sorted `starts[]` and `ends[]`.
   - Advance `endPtr` while `ends[endPtr] <= start` (boundary touching reuses the same room).
   - Increment `rooms` and track `maxRooms`.
2. **Assignment + cooldown variant (`assignRooms`) — two min-heaps.**
   - Sort meetings by `(start ASC, end ASC, id ASC)`.
   - `busy` heap tracks `(end + cooldownMinutes, roomNumber)`.
   - `free` heap reuses the lowest 1-based room number.
   - Track `peakOverlapTime` whenever `busy.size()` sets a new maximum.

## Complexity
- Time: **O(n log n)**. Space: **O(n)**.
