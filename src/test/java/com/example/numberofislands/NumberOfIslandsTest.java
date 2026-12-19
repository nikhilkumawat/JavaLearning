package com.example.numberofislands;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NumberOfIslandsTest {

    @Test
    void allThreeAlgorithmsMatchAndDoNotMutateInput() {
        char[][] grid = {
                {'1', '1', '0', '0', '0'},
                {'1', '1', '0', '0', '0'},
                {'0', '0', '1', '0', '0'},
                {'0', '0', '0', '1', '1'}
        };

        assertEquals(3, NumberOfIslands.countIslandsBfs(grid));
        assertEquals(3, NumberOfIslands.countIslandsDfs(grid));
        assertEquals(3, NumberOfIslands.countIslandsUnionFind(grid));
        assertEquals('1', grid[0][0]); // input preserved
    }

    @Test
    void handlesEmptyAllWaterAllLandAndDiagonals() {
        assertEquals(0, NumberOfIslands.countIslandsBfs(new char[0][0]));
        assertEquals(0, NumberOfIslands.countIslandsUnionFind(new char[][]{{'0', '0'}, {'0', '0'}}));
        assertEquals(1, NumberOfIslands.countIslandsDfs(new char[][]{{'1', '1'}, {'1', '1'}}));
        // Diagonal cells are separate islands
        char[][] diagonal = {{'1', '0'}, {'0', '1'}};
        assertEquals(2, NumberOfIslands.countIslandsBfs(diagonal));
        assertEquals(2, NumberOfIslands.countIslandsDfs(diagonal));
        assertEquals(2, NumberOfIslands.countIslandsUnionFind(diagonal));
    }

    @Test
    void rejectsNonRectangularGrid() {
        char[][] jagged = {{'1', '0'}, {'1'}};
        assertThrows(IllegalArgumentException.class, () -> NumberOfIslands.countIslandsBfs(jagged));
    }
}
