package com.example.filesystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * In-memory hierarchical directory file system supporting {@code mkdir}, {@code pwd},
 * {@code ls}, and {@code cd} with {@code .}, {@code ..}, and glob wildcards ({@code *}, {@code ?}).
 */
public class InMemoryFileSystem {

    private static final class Directory {
        final String name;
        final Directory parent;
        final Map<String, Directory> children = new TreeMap<>();

        Directory(String name, Directory parent) {
            this.name = name;
            this.parent = parent;
        }
    }

    private final Directory root = new Directory("", null);
    private Directory cwd = root;

    /**
     * Creates a directory and any missing parent directories ({@code mkdir -p}).
     */
    public void mkdir(String path) {
        validatePath(path);
        String[] segments = path.split("/");
        Directory current = path.startsWith("/") ? root : cwd;

        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment)) {
                continue;
            }
            if ("..".equals(segment)) {
                current = (current.parent != null) ? current.parent : root;
                continue;
            }
            if (containsWildcard(segment)) {
                throw new IllegalArgumentException("Wildcards are not allowed in mkdir: " + path);
            }
            Directory parent = current;
            current = current.children.computeIfAbsent(segment, name -> new Directory(name, parent));
        }
    }

    /**
     * Returns the absolute path of the current working directory.
     */
    public String pwd() {
        return formatPath(cwd);
    }

    /**
     * Changes the current working directory. Supports absolute paths, relative paths,
     * {@code .}, {@code ..}, and segment wildcards ({@code *} and {@code ?}) with backtracking.
     * If multiple directories match, selects the lexicographically first match.
     */
    public void cd(String path) {
        validatePath(path);
        List<Directory> matches = resolveDirectories(path);
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("Directory not found: " + path);
        }
        cwd = matches.get(0);
    }

    /**
     * Returns all sorted absolute paths matching the given path pattern.
     */
    public List<String> resolve(String pattern) {
        validatePath(pattern);
        List<Directory> matches = resolveDirectories(pattern);
        List<String> paths = new ArrayList<>(matches.size());
        for (Directory dir : matches) {
            paths.add(formatPath(dir));
        }
        return paths;
    }

    public List<String> ls() {
        return Collections.unmodifiableList(new ArrayList<>(cwd.children.keySet()));
    }

    public List<String> ls(String path) {
        validatePath(path);
        List<Directory> matches = resolveDirectories(path);
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("Directory not found: " + path);
        }
        return Collections.unmodifiableList(new ArrayList<>(matches.get(0).children.keySet()));
    }

    private List<Directory> resolveDirectories(String path) {
        String[] rawSegments = path.split("/");
        List<String> segments = new ArrayList<>();
        for (String seg : rawSegments) {
            if (!seg.isEmpty()) {
                segments.add(seg);
            }
        }
        Directory start = path.startsWith("/") ? root : cwd;
        List<Directory> results = new ArrayList<>();
        matchRecursive(start, segments, 0, results);
        return results;
    }

    private void matchRecursive(Directory current, List<String> segments, int index, List<Directory> results) {
        if (index == segments.size()) {
            results.add(current);
            return;
        }
        String seg = segments.get(index);
        if (".".equals(seg)) {
            matchRecursive(current, segments, index + 1, results);
        } else if ("..".equals(seg)) {
            Directory parent = (current.parent != null) ? current.parent : root;
            matchRecursive(parent, segments, index + 1, results);
        } else if (containsWildcard(seg)) {
            // TreeMap iterates keys in sorted lexicographical order.
            for (Map.Entry<String, Directory> entry : current.children.entrySet()) {
                if (wildcardMatch(entry.getKey(), seg)) {
                    matchRecursive(entry.getValue(), segments, index + 1, results);
                }
            }
        } else {
            Directory child = current.children.get(seg);
            if (child != null) {
                matchRecursive(child, segments, index + 1, results);
            }
        }
    }

    /**
     * Glob matcher supporting {@code *} (0 or more chars) and {@code ?} (exactly 1 char)
     * in {@code O(text.length * pattern.length)} worst case with DP.
     */
    static boolean wildcardMatch(String text, String pattern) {
        int m = text.length();
        int n = pattern.length();
        int ti = 0;
        int pi = 0;
        int starIdx = -1;
        int matchIdx = 0;

        while (ti < m) {
            if (pi < n && (pattern.charAt(pi) == '?' || pattern.charAt(pi) == text.charAt(ti))) {
                ti++;
                pi++;
            } else if (pi < n && pattern.charAt(pi) == '*') {
                starIdx = pi;
                matchIdx = ti;
                pi++;
            } else if (starIdx != -1) {
                pi = starIdx + 1;
                matchIdx++;
                ti = matchIdx;
            } else {
                return false;
            }
        }

        while (pi < n && pattern.charAt(pi) == '*') {
            pi++;
        }
        return pi == n;
    }

    private String formatPath(Directory dir) {
        if (dir == root) {
            return "/";
        }
        List<String> parts = new ArrayList<>();
        for (Directory cur = dir; cur != root; cur = cur.parent) {
            parts.add(cur.name);
        }
        Collections.reverse(parts);
        return "/" + String.join("/", parts);
    }

    private static boolean containsWildcard(String segment) {
        return segment.indexOf('*') >= 0 || segment.indexOf('?') >= 0;
    }

    private static void validatePath(String path) {
        Objects.requireNonNull(path, "path must not be null");
        if (path.isBlank()) {
            throw new IllegalArgumentException("path must not be blank");
        }
    }
}
