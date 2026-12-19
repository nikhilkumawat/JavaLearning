package com.example.numberofislands;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * Solves Number of Islands in strict, clean Java using three approaches:
 * <ul>
 *   <li>Iterative BFS (non-mutating, safe on very large grids)</li>
 *   <li>Recursive DFS (concise textbook version)</li>
 *   <li>Union-Find (Disjoint Set Union, ideal for dynamic land additions)</li>
 * </ul>
 * Islands are connected horizontally and vertically (4-directional).
 */
public final class NumberOfIslands {

    private static final int[][] DIRS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    private NumberOfIslands() {
    }

    public static int countIslandsBfs(char[][] grid) {
        validateGrid(grid);
        if (grid.length == 0 || grid[0].length == 0) {
            return 0;
        }
        int rows = grid.length;
        int cols = grid[0].length;
        boolean[][] visited = new boolean[rows][cols];
        Deque<int[]> queue = new ArrayDeque<>();
        int islands = 0;

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (grid[r][c] == '1' && !visited[r][c]) {
                    islands++;
                    visited[r][c] = true;
                    queue.offer(new int[]{r, c});
                    while (!queue.isEmpty()) {
                        int[] cell = queue.poll();
                        for (int[] d : DIRS) {
                            int nr = cell[0] + d[0];
                            int nc = cell[1] + d[1];
                            if (nr >= 0 && nr < rows && nc >= 0 && nc < cols
                                    && grid[nr][nc] == '1' && !visited[nr][nc]) {
                                visited[nr][nc] = true;
                                queue.offer(new int[]{nr, nc});
                            }
                        }
                    }
                }
            }
        }
        return islands;
    }

    public static int countIslandsDfs(char[][] grid) {
        validateGrid(grid);
        if (grid.length == 0 || grid[0].length == 0) {
            return 0;
        }
        int rows = grid.length;
        int cols = grid[0].length;
        boolean[][] visited = new boolean[rows][cols];
        int islands = 0;

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (grid[r][c] == '1' && !visited[r][c]) {
                    islands++;
                    dfs(grid, visited, r, c, rows, cols);
                }
            }
        }
        return islands;
    }

    public static int countIslandsUnionFind(char[][] grid) {
        validateGrid(grid);
        if (grid.length == 0 || grid[0].length == 0) {
            return 0;
        }
        int rows = grid.length;
        int cols = grid[0].length;
        UnionFind uf = new UnionFind(rows * cols);

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (grid[r][c] != '1') {
                    continue;
                }
                int id = r * cols + c;
                uf.activate(id);
                if (r > 0 && grid[r - 1][c] == '1') {
                    uf.union(id, (r - 1) * cols + c);
                }
                if (c > 0 && grid[r][c - 1] == '1') {
                    uf.union(id, r * cols + (c - 1));
                }
            }
        }
        return uf.components;
    }

    private static void dfs(char[][] grid, boolean[][] visited, int r, int c, int rows, int cols) {
        if (r < 0 || r >= rows || c < 0 || c >= cols || visited[r][c] || grid[r][c] != '1') {
            return;
        }
        visited[r][c] = true;
        dfs(grid, visited, r - 1, c, rows, cols);
        dfs(grid, visited, r + 1, c, rows, cols);
        dfs(grid, visited, r, c - 1, rows, cols);
        dfs(grid, visited, r, c + 1, rows, cols);
    }

    private static void validateGrid(char[][] grid) {
        Objects.requireNonNull(grid, "grid must not be null");
        if (grid.length == 0) {
            return;
        }
        int expectedCols = grid[0].length;
        for (char[] row : grid) {
            Objects.requireNonNull(row, "grid row must not be null");
            if (row.length != expectedCols) {
                throw new IllegalArgumentException("Grid must be rectangular");
            }
        }
    }

    private static final class UnionFind {
        private final int[] parent;
        private final int[] rank;
        private final boolean[] active;
        int components;

        UnionFind(int size) {
            parent = new int[size];
            rank = new int[size];
            active = new boolean[size];
            for (int i = 0; i < size; i++) {
                parent[i] = i;
            }
        }

        void activate(int x) {
            if (!active[x]) {
                active[x] = true;
                components++;
            }
        }

        int find(int x) {
            while (parent[x] != x) {
                parent[x] = parent[parent[x]];
                x = parent[x];
            }
            return x;
        }

        void union(int a, int b) {
            int ra = find(a);
            int rb = find(b);
            if (ra == rb) {
                return;
            }
            if (rank[ra] < rank[rb]) {
                parent[ra] = rb;
            } else if (rank[ra] > rank[rb]) {
                parent[rb] = ra;
            } else {
                parent[rb] = ra;
                rank[ra]++;
            }
            components--;
        }
    }
}
