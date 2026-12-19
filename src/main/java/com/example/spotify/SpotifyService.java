package com.example.spotify;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Core in-memory Spotify LLD service covering catalog, playlists, strategy-based search,
 * and per-user playback queue with play/pause/next/previous/repeat controls.
 */
public class SpotifyService {

    public enum PlaybackStatus {
        STOPPED,
        PLAYING,
        PAUSED
    }

    public static final class PlayerState {
        private List<Song> queue = new ArrayList<>();
        private int currentIndex = -1;
        private PlaybackStatus status = PlaybackStatus.STOPPED;
        private boolean repeat;

        public Optional<Song> currentSong() {
            if (currentIndex < 0 || currentIndex >= queue.size()) {
                return Optional.empty();
            }
            return Optional.of(queue.get(currentIndex));
        }

        public PlaybackStatus getStatus() {
            return status;
        }

        public boolean isRepeat() {
            return repeat;
        }

        public void setRepeat(boolean repeat) {
            this.repeat = repeat;
        }
    }

    private final Map<String, Song> catalog = new HashMap<>();
    private final Map<String, Playlist> playlists = new HashMap<>();
    private final Map<String, PlayerState> players = new HashMap<>();

    public void registerUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("userId must not be null or blank");
        }
        players.computeIfAbsent(userId, k -> new PlayerState());
    }

    public void addSong(Song song) {
        Objects.requireNonNull(song, "song must not be null");
        if (catalog.putIfAbsent(song.id(), song) != null) {
            throw new IllegalArgumentException("Duplicate song id: " + song.id());
        }
    }

    public Playlist createPlaylist(String userId, String name) {
        requirePlayer(userId);
        String id = UUID.randomUUID().toString();
        Playlist playlist = new Playlist(id, name, userId);
        playlists.put(id, playlist);
        return playlist;
    }

    public void addSongToPlaylist(String playlistId, String songId) {
        Playlist playlist = requirePlaylist(playlistId);
        Song song = requireSong(songId);
        playlist.addSong(song);
    }

    public boolean removeSongFromPlaylist(String playlistId, String songId) {
        return requirePlaylist(playlistId).removeSong(songId);
    }

    public List<Song> search(String query, SearchStrategy strategy) {
        Objects.requireNonNull(query, "query must not be null");
        Objects.requireNonNull(strategy, "strategy must not be null");
        List<Song> matches = new ArrayList<>();
        for (Song song : catalog.values()) {
            if (strategy.matches(song, query)) {
                matches.add(song);
            }
        }
        return matches;
    }

    public Song playPlaylist(String userId, String playlistId) {
        PlayerState player = requirePlayer(userId);
        Playlist playlist = requirePlaylist(playlistId);
        if (playlist.getSongs().isEmpty()) {
            throw new IllegalStateException("Playlist is empty: " + playlist.getName());
        }
        player.queue = new ArrayList<>(playlist.getSongs());
        player.currentIndex = 0;
        player.status = PlaybackStatus.PLAYING;
        return player.queue.get(0);
    }

    public void pause(String userId) {
        PlayerState player = requirePlayer(userId);
        if (player.status == PlaybackStatus.PLAYING) {
            player.status = PlaybackStatus.PAUSED;
        }
    }

    public void resume(String userId) {
        PlayerState player = requirePlayer(userId);
        if (player.status == PlaybackStatus.PAUSED && player.currentSong().isPresent()) {
            player.status = PlaybackStatus.PLAYING;
        }
    }

    public Optional<Song> next(String userId) {
        PlayerState player = requirePlayer(userId);
        if (player.queue.isEmpty()) {
            return Optional.empty();
        }
        if (player.currentIndex + 1 < player.queue.size()) {
            player.currentIndex++;
            player.status = PlaybackStatus.PLAYING;
            return player.currentSong();
        }
        if (player.repeat) {
            player.currentIndex = 0;
            player.status = PlaybackStatus.PLAYING;
            return player.currentSong();
        }
        player.status = PlaybackStatus.STOPPED;
        return Optional.empty();
    }

    public Optional<Song> previous(String userId) {
        PlayerState player = requirePlayer(userId);
        if (player.queue.isEmpty() || player.currentIndex <= 0) {
            return player.currentSong();
        }
        player.currentIndex--;
        player.status = PlaybackStatus.PLAYING;
        return player.currentSong();
    }

    public PlayerState getPlayerState(String userId) {
        return requirePlayer(userId);
    }

    private PlayerState requirePlayer(String userId) {
        PlayerState player = players.get(userId);
        if (player == null) {
            throw new IllegalArgumentException("Unknown user: " + userId);
        }
        return player;
    }

    private Playlist requirePlaylist(String playlistId) {
        Playlist playlist = playlists.get(playlistId);
        if (playlist == null) {
            throw new IllegalArgumentException("Unknown playlist: " + playlistId);
        }
        return playlist;
    }

    private Song requireSong(String songId) {
        Song song = catalog.get(songId);
        if (song == null) {
            throw new IllegalArgumentException("Unknown song: " + songId);
        }
        return song;
    }
}
