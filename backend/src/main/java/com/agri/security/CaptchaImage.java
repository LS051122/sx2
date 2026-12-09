package com.agri.security;

import ar.com.hjg.pngj.ImageInfo;
import ar.com.hjg.pngj.ImageLineInt;
import ar.com.hjg.pngj.PngWriter;
import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

final class CaptchaImage {
    private static final int WIDTH = 112;
    private static final int HEIGHT = 40;
    private static final String[] DIGITS = {
        "abcdef", "bc", "abdeg", "abcdg", "bcfg", "acdfg", "acdefg", "abc", "abcdefg", "abcdfg"
    };
    private static final int[][] SEGMENTS = {
        {3, 0, 11, 3}, {14, 3, 3, 10}, {14, 16, 3, 10}, {3, 26, 11, 3},
        {0, 16, 3, 10}, {0, 3, 3, 10}, {3, 13, 11, 3}
    };

    private CaptchaImage() {}

    static String render(String answer, SecureRandom random) {
        int[][] pixels = new int[HEIGHT][WIDTH];
        for (int[] row : pixels) {
            Arrays.fill(row, 255);
        }
        for (int i = 0; i < 230; i++) {
            pixels[random.nextInt(HEIGHT)][random.nextInt(WIDTH)] = 170 + random.nextInt(60);
        }
        for (int i = 0; i < answer.length(); i++) {
            int x = 14 + i * 23;
            int y = 4 + random.nextInt(6);
            for (int segment : DIGITS[answer.charAt(i) - '0'].chars().toArray()) {
                int[] shape = SEGMENTS[segment - 'a'];
                for (int row = y + shape[1]; row < y + shape[1] + shape[3]; row++) {
                    Arrays.fill(pixels[row], x + shape[0], x + shape[0] + shape[2], 12);
                }
            }
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        ImageInfo info = new ImageInfo(WIDTH, HEIGHT, 8, false, true, false);
        PngWriter png = new PngWriter(buffer, info);
        ImageLineInt scanline = new ImageLineInt(info);
        for (int y = 0; y < HEIGHT; y++) {
            System.arraycopy(pixels[y], 0, scanline.getScanline(), 0, WIDTH);
            png.writeRow(scanline, y);
        }
        png.end();
        return Base64.getEncoder().encodeToString(buffer.toByteArray());
    }
}
