package com.example.spotify;

/**
 * Immutable catalog track.
 */
public record Song(String id, String title, String artist, String genre, int durationSeconds) {
    public Song {
        if (id == null || id.isBlank() || title == null || title.isBlank()
                || artist == null || artist.isBlank() || genre == null || genre.isBlank()) {
            throw new IllegalArgumentException("Song metadata must not be null or blank");
        }
        if (durationSeconds <= 0) {
            throw new IllegalArgumentException("durationSeconds must be positive");
        }
    }
}
