package com.mrtgames.core.rendering;

/** Только декоративные эффекты. Значения не влияют на симуляцию и генератор случайных чисел боя. */
public final class VisualQuality {
    public enum Mode { HIGH, AUTO, LOW, MEDIUM }
    public enum Detail {
        LOW(30, 2, 1, 1, 3),
        MEDIUM(60, 5, 2, 2, 2),
        HIGH(100, 8, 4, 3, 1);

        public final int starsPercent, particles, smoke, sparks, fragmentStride;

        Detail(int starsPercent, int particles, int smoke, int sparks, int fragmentStride) {
            this.starsPercent = starsPercent;
            this.particles = particles;
            this.smoke = smoke;
            this.sparks = sparks;
            this.fragmentStride = fragmentStride;
        }
    }

    private Mode mode = Mode.HIGH;
    private Detail detail = Detail.HIGH;
    private int frames, slowWindows, fastWindows;
    private double elapsed;

    public Mode mode() { return mode; }
    public Detail detail() { return detail; }

    public void select(String name) {
        try {
            mode = Mode.valueOf(name);
        } catch (IllegalArgumentException ex) {
            mode = Mode.HIGH;
        }
        detail = mode == Mode.AUTO ? Detail.HIGH : Detail.valueOf(mode.name());
        resetSamples();
    }

    public void next() {
        Mode[] modes = Mode.values();
        select(modes[(mode.ordinal()+1) % modes.length].name());
    }

    private void resetSamples() {
        frames = slowWindows = fastWindows = 0;
        elapsed = 0;
    }

    /** Понижаем после двух медленных секунд, повышаем после десяти устойчивых.
     * Пауза, сворачивание и длинные остановки не участвуют в оценке. */
    public void sample(float delta, boolean playing) {
        if (mode != Mode.AUTO) return;
        if (!playing || !(delta > 0) || delta > .25f) {
            resetSamples();
            return;
        }
        elapsed += delta;
        frames++;
        if (elapsed < 1) return;
        double fps = frames / elapsed;
        frames = 0;
        elapsed = 0;
        slowWindows = fps < 53 ? slowWindows+1 : 0;
        fastWindows = fps >= 59 ? fastWindows+1 : 0;
        if (slowWindows >= 2 && detail != Detail.LOW) {
            detail = detail == Detail.HIGH ? Detail.MEDIUM : Detail.LOW;
            resetSamples();
        } else if (fastWindows >= 10 && detail != Detail.HIGH) {
            detail = detail == Detail.LOW ? Detail.MEDIUM : Detail.HIGH;
            resetSamples();
        }
    }
}
