package com.example.spotify;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpotifyServiceTest {

    @Test
    void managesPlaylistsSearchAndPlaybackControls() {
        SpotifyService spotify = new SpotifyService();
        spotify.registerUser("u1");
        Song s1 = new Song("s1", "Midnight Echo", "Aria", "Synth", 200);
        Song s2 = new Song("s2", "Solar Drift", "Nova", "Ambient", 180);
        spotify.addSong(s1);
        spotify.addSong(s2);

        assertEquals(List.of(s1), spotify.search("midnight", SearchStrategy.byTitle()));
        assertEquals(List.of(s2), spotify.search("Nova", SearchStrategy.byArtist()));
        assertEquals(List.of(s1), spotify.search("synth", SearchStrategy.byGenre()));

        Playlist p = spotify.createPlaylist("u1", "Focus");
        spotify.addSongToPlaylist(p.getId(), "s1");
        spotify.addSongToPlaylist(p.getId(), "s2");

        assertEquals(s1, spotify.playPlaylist("u1", p.getId()));
        spotify.pause("u1");
        assertEquals(SpotifyService.PlaybackStatus.PAUSED, spotify.getPlayerState("u1").getStatus());
        spotify.resume("u1");
        assertEquals(SpotifyService.PlaybackStatus.PLAYING, spotify.getPlayerState("u1").getStatus());

        assertEquals(s2, spotify.next("u1").orElseThrow());
        assertEquals(s1, spotify.previous("u1").orElseThrow());

        spotify.getPlayerState("u1").setRepeat(true);
        assertEquals(s2, spotify.next("u1").orElseThrow());
        assertEquals(s1, spotify.next("u1").orElseThrow()); // wrapped via repeat
    }
}
