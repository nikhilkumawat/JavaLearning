package com.example.filesystem;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InMemoryFileSystemTest {

    @Test
    void supportsMkdirPwdAndRelativeCd() {
        InMemoryFileSystem fs = new InMemoryFileSystem();
        assertEquals("/", fs.pwd());

        fs.mkdir("/home/alice/docs");
        fs.mkdir("/home/alice/downloads");
        fs.cd("/home/alice/docs");
        assertEquals("/home/alice/docs", fs.pwd());

        fs.cd("../downloads");
        assertEquals("/home/alice/downloads", fs.pwd());

        fs.cd("/../../../");
        assertEquals("/", fs.pwd());
    }

    @Test
    void supportsWildcardCdWithBacktracking() {
        InMemoryFileSystem fs = new InMemoryFileSystem();
        fs.mkdir("/projects/alpha/src");
        fs.mkdir("/projects/beta/target");
        fs.mkdir("/projects/gamma/target");

        // /projects/alpha has no "target", so backtracking must land in /projects/beta/target
        fs.cd("/projects/*/target");
        assertEquals("/projects/beta/target", fs.pwd());

        assertEquals(List.of("/projects/beta/target", "/projects/gamma/target"),
                fs.resolve("/projects/*/target"));

        fs.cd("/projects/?lpha/src");
        assertEquals("/projects/alpha/src", fs.pwd());
    }

    @Test
    void rejectsInvalidPathsAndMissingDirectories() {
        InMemoryFileSystem fs = new InMemoryFileSystem();
        assertThrows(IllegalArgumentException.class, () -> fs.mkdir("/bad/*/name"));
        assertThrows(IllegalArgumentException.class, () -> fs.cd("/does/not/exist"));
        assertThrows(IllegalArgumentException.class, () -> fs.cd(" "));
    }
}
