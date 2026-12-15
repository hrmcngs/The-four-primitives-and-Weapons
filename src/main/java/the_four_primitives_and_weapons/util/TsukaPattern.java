package the_four_primitives_and_weapons.util;

/** Stylized wrap masks in normalized handle coordinates; true exposes the underlay. */
public final class TsukaPattern {
    private TsukaPattern() {}
    public static boolean supported(String style) {
        return "hineri".equals(style) || "katate".equals(style) || "hira".equals(style)
            || "spiral".equals(style) || "basket".equals(style)
            || "checker".equals(style) || "chevron".equals(style) || "rings".equals(style)
            || "double_spiral".equals(style) || "ladder".equals(style) || "scales".equals(style);
    }
    public static boolean underlay(String style, double across, double along) {
        if ("katate".equals(style) && along > .28 && along < .72) return false;
        double phase = along * 6 % 1;
        double diagonal = (along * 6 + across) % 1;
        // Evaluate at the same normalized coordinates as the existing handle mesh.
        if ("checker".equals(style)) return ((int)(across * 4) + (int)(along * 12)) % 2 == 0;
        if ("chevron".equals(style)) return (along * 6 + Math.abs(across - .5) * 2) % 1 > .5;
        if ("rings".equals(style)) return phase > .33 && phase < .67;
        if ("double_spiral".equals(style)) return (along * 12 + across) % 1 > .58;
        if ("ladder".equals(style)) return across > .25 && across < .75 && phase > .33;
        if ("scales".equals(style)) {
            int row = (int)(along * 12);
            double offset = (across * 2 + (row % 2) * .5) % 1;
            return Math.pow((offset - .5) * 2, 2) + Math.pow((along * 12 % 1) * 1.3, 2) < .65;
        }
        if ("spiral".equals(style)) return diagonal > .58;
        if ("basket".equals(style)) {
            double reverse = (along * 6 + 1 - across) % 1;
            return diagonal > .32 && reverse > .32;
        }
        if ("hira".equals(style)) return phase > .80;
        return Math.abs(across - .5) * 2 + Math.abs(phase - .5) * 2 < .72;
    }
}
