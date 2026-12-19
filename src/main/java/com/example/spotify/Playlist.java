package com.example.spotify;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * User-owned ordered playlist of songs.
 */
public class Playlist {

    private final String id;
    private final String name;
    private final String ownerUserId;
    private final List<Song> songs = new ArrayList<>();

    public Playlist(String id, String name, String ownerUserId) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.ownerUserId = Objects.requireNonNull(ownerUserId, "ownerUserId must not be null");
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getOwnerUserId() {
        return ownerUserId;
    }

    public void addSong(Song song) {
        Objects.requireNonNull(song, "song must not be null");
        songs.add(song);
    }

    public boolean removeSong(String songId) {
        return songs.removeIf(s -> s.id().equals(songId));
    }

    public List<Song> getSongs() {
        return Collections.unmodifiableList(songs);
    }
}
