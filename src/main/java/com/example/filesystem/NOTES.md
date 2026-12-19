# In-Memory File System Notes

![In-Memory File System — mkdir, pwd & Wildcard cd](./filesystem-infographic.svg)

**Package:** `com.example.filesystem`  
**Code:** `InMemoryFileSystem.java`  
**Tests:** `src/test/java/com/example/filesystem/InMemoryFileSystemTest.java`

## Problem
Build an in-memory directory tree supporting:
- `mkdir(path)` (creates missing parent directories)
- `pwd()` (returns current absolute path)
- `cd(path)` (supports absolute paths, relative paths, `.`, `..`, and wildcards `*` and `?`)

## How to solve it
1. **Model each directory as a tree node.**
   - Keep `name`, `parent` pointer, and `children` in a `TreeMap<String, Directory>`.
   - `TreeMap` keeps child names sorted so wildcard results are deterministic.
2. **Implement `mkdir(path)` like `mkdir -p`.**
   - Start at `root` if path starts with `/`, else start at `cwd`.
   - Skip empty segments and `.`; move to `parent` on `..` (root stays at root).
   - Reject wildcards in `mkdir`.
   - Create any missing directory along the path.
3. **Implement `pwd()` by walking `parent` pointers.**
   Collect names back to `root`, reverse the list, and join with `/`.
4. **Implement `cd(path)` with recursive backtracking.**
   - For a normal segment, jump to `children.get(seg)`.
   - For a wildcard segment (`*` or `?`), test every child in sorted order and recurse.
   - Backtracking solves cases like `cd /projects/*/target` where `/projects/alpha` has no `target` but `/projects/beta/target` exists.
   - Choose the first (lexicographically smallest) full match. Throw if none exists.
5. **Match globs cleanly (`wildcardMatch`).**
   Use a two-pointer greedy matcher with saved star index (`*` = 0+ chars, `?` = 1 char).
   No regex injection bugs and fast execution.

## Complexity
- `mkdir` / `pwd`: **O(depth × log children)** / **O(depth)**
- `cd` with wildcards: explores matching branches using backtracking.
