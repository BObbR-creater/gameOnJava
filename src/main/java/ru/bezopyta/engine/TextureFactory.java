package ru.bezopyta.engine;

import java.nio.ByteBuffer;
import java.util.Random;

import static org.lwjgl.opengl.GL11.*;

public class TextureFactory {

    public static int createWallTexture() {
        return generateTexture((x, y) -> {
            Random r = new Random(x * 73856093 ^ y * 19349663);
            boolean crack = (Math.abs(x - y * 0.4) < 1.2) && (y > 15 && y < 50);
            boolean stain = (x > 38 && x < 56 && y > 32 && y < 52);
            boolean stripe = (x % 16 == 0);
            boolean baseboard = (y > 55);
            if (baseboard) return new int[]{28, 26, 24};
            if (crack) return new int[]{25, 22, 20};
            if (stain) return new int[]{78, 72, 42};
            if (stripe) return new int[]{95, 88, 55};
            int n = r.nextInt(14);
            return new int[]{132 + n, 124 + n, 76 + n};
        });
    }

    public static int createWallCreepyTexture() {
        return generateTexture((x, y) -> {
            boolean textBlock = (y > 18 && y < 46 && x > 10 && x < 54)
                    && ((x > 14 && x < 20) || (x > 24 && x < 30) || (x > 34 && x < 40) || (x > 44 && x < 50))
                    && ((y > 22 && y < 28) || (y > 34 && y < 40));
            if (textBlock) return new int[]{130, 15, 15};
            boolean baseboard = (y > 55);
            if (baseboard) return new int[]{22, 20, 20};
            int n = new Random(x * 12345 ^ y * 6789).nextInt(15);
            return new int[]{95 + n, 92 + n, 62 + n};
        });
    }

    public static int createFloorTexture() {
        return generateTexture((x, y) -> {
            Random r = new Random(x * 918273 ^ y * 129381);
            int n = r.nextInt(18);
            boolean grid = (x % 32 == 0 || y % 32 == 0);
            boolean blood = (x > 20 && x < 44 && y > 22 && y < 40);
            if (blood) return new int[]{35, 8, 8};
            if (grid) return new int[]{14, 15, 18};
            return new int[]{28 + n, 30 + n, 36 + n};
        });
    }

    public static int createCeilingTexture() {
        return generateTexture((x, y) -> {
            boolean grid = (x % 32 < 2 || y % 32 < 2);
            if (grid) return new int[]{45, 45, 50};
            int n = new Random(x * 33 ^ y * 77).nextInt(10);
            return new int[]{85 + n, 85 + n, 90 + n};
        });
    }

    public static int createDoorTexture() {
        return generateTexture((x, y) -> {
            if (x < 6 || x > 57 || y < 4 || y > 59) return new int[]{18, 16, 14};
            boolean panel = (x > 12 && x < 52 && y > 10 && y < 26) || (x > 12 && x < 52 && y > 34 && y < 54);
            if (panel) return new int[]{62, 44, 22};
            return new int[]{38, 26, 12};
        });
    }

    public static int createDoorLockedTexture() {
        return generateTexture((x, y) -> {
            boolean panel = (x > 12 && x < 52 && y > 10 && y < 26) || (x > 12 && x < 52 && y > 34 && y < 54);
            boolean redLight = (x > 27 && x < 37 && y > 27 && y < 33);
            if (redLight) return new int[]{255, 20, 20};
            if (panel) return new int[]{70, 20, 20};
            return new int[]{42, 12, 12};
        });
    }

    public static int createLockerTexture() {
        return generateTexture((x, y) -> {
            // Металлический шкафчик с прорезями-жалюзи
            boolean border = (x < 4 || x > 59 || y < 4 || y > 59);
            if (border) return new int[]{25, 28, 34};
            boolean centerSplit = (x > 30 && x < 34);
            if (centerSplit) return new int[]{20, 22, 26};
            boolean vent = (y > 12 && y < 28) && (x % 8 < 5);
            if (vent) return new int[]{10, 12, 14};
            boolean handle = (y > 32 && y < 44) && ((x > 25 && x < 29) || (x > 35 && x < 39));
            if (handle) return new int[]{140, 145, 150};
            int n = new Random(x * 17 ^ y * 31).nextInt(10);
            return new int[]{62 + n, 70 + n, 82 + n}; // Холодный сине-серый металл
        });
    }

    public static int createMetalTexture() {
        return generateTexture((x, y) -> {
            boolean led = (x > 8 && x < 14 && y % 16 < 4);
            if (led) return new int[]{30, 255, 80};
            boolean grill = (x % 8 < 3 && y > 10 && y < 54);
            if (grill) return new int[]{20, 22, 24};
            int n = new Random(x * 55 ^ y * 99).nextInt(14);
            return new int[]{52 + n, 56 + n, 62 + n};
        });
    }

    public static int createWhiteTexture() {
        return generateTexture((x, y) -> new int[]{255, 255, 255});
    }

    @FunctionalInterface
    interface PixelFunc {
        int[] color(int x, int y);
    }

    private static int generateTexture(PixelFunc func) {
        int size = 64;
        ByteBuffer buffer = ByteBuffer.allocateDirect(size * size * 4);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int[] rgb = func.color(x, y);
                buffer.put((byte) rgb[0]);
                buffer.put((byte) rgb[1]);
                buffer.put((byte) rgb[2]);
                buffer.put((byte) 255);
            }
        }
        buffer.flip();

        int texId = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texId);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, size, size, 0, GL_RGBA, GL_UNSIGNED_BYTE, buffer);
        glBindTexture(GL_TEXTURE_2D, 0);
        return texId;
    }
}