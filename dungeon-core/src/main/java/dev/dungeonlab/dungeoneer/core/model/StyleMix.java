package dev.dungeonlab.dungeoneer.core.model;

/**
 * Style-mix weights for floor composition: structured labyrinth vs vertical
 * set-pieces vs organic cavern districts. Must sum to 1.0.
 */
public record StyleMix(double structured, double vertical, double cavern) {

    public static StyleMix DEFAULT = new StyleMix(0.7, 0.2, 0.1);

    public StyleMix {
        requireWeight(structured, "structured");
        requireWeight(vertical, "vertical");
        requireWeight(cavern, "cavern");
        double sum = structured + vertical + cavern;
        if (Math.abs(sum - 1.0) > 1e-6) {
            throw new IllegalArgumentException(
                    "style mix weights must sum to 1.0, got " + sum);
        }
    }

    public StyleMix validate() {
        double sum = structured + vertical + cavern;
        if (Math.abs(sum - 1.0) > 1e-6) {
            throw new IllegalArgumentException(
                    "style mix weights must sum to 1.0, got " + sum);
        }
        return this;
    }

    private static void requireWeight(double w, String name) {
        if (w < 0 || w > 1) {
            throw new IllegalArgumentException(name + " weight out of range: " + w);
        }
    }
}
