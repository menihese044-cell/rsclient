package dev.rsclient;

/** Helper warna: HEX <-> RGB, dan HSV <-> RGB untuk color picker. */
public final class Hex {
    /** "#B388FF", "B388FF", atau "#abc" -> 0xRRGGBB. Return -1 kalau nggak valid. */
    public static int parse(String s) {
        if (s == null || s.length() > 16) return -1;
        String t = s.trim();
        if (t.startsWith("#")) t = t.substring(1);
        if (t.length() == 3) {
            t = "" + t.charAt(0) + t.charAt(0) + t.charAt(1) + t.charAt(1) + t.charAt(2) + t.charAt(2);
        }
        if (!t.matches("[0-9A-Fa-f]{6}")) return -1;
        return Integer.parseInt(t, 16);
    }

    public static String format(int rgb) {
        return String.format("#%06X", rgb & 0xFFFFFF);
    }

    /** h 0..360, s 0..1, v 0..1 -> 0xRRGGBB. */
    public static int hsvToRgb(float h, float s, float v) {
        float c = v * s;
        float hh = (((h % 360f) + 360f) % 360f) / 60f;
        float x = c * (1f - Math.abs(hh % 2f - 1f));
        float r, g, b;
        if (hh < 1f) { r = c; g = x; b = 0f; }
        else if (hh < 2f) { r = x; g = c; b = 0f; }
        else if (hh < 3f) { r = 0f; g = c; b = x; }
        else if (hh < 4f) { r = 0f; g = x; b = c; }
        else if (hh < 5f) { r = x; g = 0f; b = c; }
        else { r = c; g = 0f; b = x; }
        float m = v - c;
        return (to255(r + m) << 16) | (to255(g + m) << 8) | to255(b + m);
    }

    /** 0xRRGGBB -> {h 0..360, s 0..1, v 0..1}. */
    public static float[] rgbToHsv(int rgb) {
        float r = ((rgb >> 16) & 255) / 255f;
        float g = ((rgb >> 8) & 255) / 255f;
        float b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h = 0f;
        if (d > 0f) {
            if (max == r) h = 60f * (((g - b) / d) % 6f);
            else if (max == g) h = 60f * ((b - r) / d + 2f);
            else h = 60f * ((r - g) / d + 4f);
        }
        if (h < 0f) h += 360f;
        float s = max == 0f ? 0f : d / max;
        return new float[]{h, s, max};
    }

    private static int to255(float f) {
        return Math.max(0, Math.min(255, Math.round(f * 255f)));
    }

    private Hex() {}
}
