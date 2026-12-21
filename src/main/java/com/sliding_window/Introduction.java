package com.sliding_window;

import java.util.Arrays;

public class Introduction {
    static void main(String[] args){
        int[] input = new int[]{1, 3, 2, 6, -1, 4, 1, 8, 2};
        int k = 5;
        double[] output = findAverageSubArrays(input, k);
        System.out.println(Arrays.toString(output));
    }

    public static double[] findAverageSubArrays(int[] nums, int k){
        double[] result = new double[nums.length - k + 1];
        for(int i=0; i<=nums.length-k; i++){
            double sum = 0;
            for(int j=i; j<i+k; j++){
                sum += nums[j];
            }
            result[i] = sum/k;
        }
        return result;
    }
}
