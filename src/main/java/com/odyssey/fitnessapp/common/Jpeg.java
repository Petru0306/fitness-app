package com.odyssey.fitnessapp.common;

public final class Jpeg {

    private Jpeg() {
    }

    /** True when the bytes start with a JPEG SOI marker followed by another marker. */
    public static boolean looksLikeJpeg(byte[] content) {
        return content.length > 3 && (content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF;
    }
}
