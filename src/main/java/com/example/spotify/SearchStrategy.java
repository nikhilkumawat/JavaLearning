package com.example.spotify;

/**
 * Strategy interface for searching the Spotify catalog (open for extension).
 */
@FunctionalInterface
public interface SearchStrategy {

    boolean matches(Song song, String query);

    static SearchStrategy byTitle() {
        return (song, query) -> song.title().toLowerCase().contains(query.toLowerCase());
    }

    static SearchStrategy byArtist() {
        return (song, query) -> song.artist().toLowerCase().contains(query.toLowerCase());
    }

    static SearchStrategy byGenre() {
        return (song, query) -> song.genre().equalsIgnoreCase(query);
    }
}
