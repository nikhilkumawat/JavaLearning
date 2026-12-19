# Spotify LLD Notes

![Spotify LLD — Catalog, Playlists & Player State](./spotify-infographic.svg)

**Package:** `com.example.spotify`  
**Code:** `Song.java`, `Playlist.java`, `SearchStrategy.java`, `SpotifyService.java`  
**Tests:** `src/test/java/com/example/spotify/SpotifyServiceTest.java`

## Problem
Design an in-memory music streaming service with users, song catalog, playlists, extensible search, and playback controls.

## Core components
1. **`Song` (immutable record):** `id`, `title`, `artist`, `genre`, `durationSeconds`.
2. **`Playlist`:** user-owned ordered list of songs (`addSong`, `removeSong`, read-only view).
3. **`SearchStrategy` (Strategy Pattern):** plug in `byTitle()`, `byArtist()`, `byGenre()`, or custom filters without changing `SpotifyService`.
4. **`PlayerState` (per user):** tracks `queue`, `currentIndex`, `PlaybackStatus` (`STOPPED`, `PLAYING`, `PAUSED`), and `repeat`.
5. **`SpotifyService`:** coordinates catalog, playlists, search, `playPlaylist`, `pause`, `resume`, `next`, and `previous`.

## Easy follow-up extensions
- Add `shuffle` mode using a shuffled index list.
- Persist audio files in object storage (S3 + CDN) with presigned streaming URLs.
- Track listening history and top-played songs with a sliding window.
