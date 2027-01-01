package com.mrtgames.core.ui;

/**
 * Общая логическая сетка интерфейса. Все экраны используют базовую область
 * 400x600, а этот класс не даёт соседним элементам пересекаться.
 */
public final class UiLayout {
    public static final int WIDTH = 400;
    public static final int HEIGHT = 600;
    public static final int SAFE_GAP = 4;

    private UiLayout() { }
    private static int availableWidth=WIDTH;
    public static int availableWidth() { return availableWidth; }
    public static void viewport(int width,int height) {
        availableWidth=Math.max(WIDTH, Math.round(HEIGHT*width/(float)Math.max(1,height)));
    }
    public static boolean wide() { return availableWidth>=800; }

    /** Возвращает центры равных строк с гарантированным минимальным зазором. */
    public static int[] stack(int top, int bottom, int count, int preferredHeight, int gap) {
        if (count <= 0) return new int[0];
        int safeGap = Math.max(0, gap);
        int height = Math.min(preferredHeight,
                Math.max(1, (bottom - top - safeGap * (count - 1)) / count));
        int[] centers = new int[count];
        for (int i = 0; i < count; i++) {
            centers[i] = top + height / 2 + i * (height + safeGap);
        }
        return centers;
    }

    /** Ограничивает ширину элемента безопасными полями логического экрана. */
    public static int width(int requested, int margin) {
        int safe = Math.max(0, margin);
        return Math.max(1, Math.min(requested, WIDTH - safe * 2));
    }

    /** Проверяет, что два вертикальных элемента не пересекаются. */
    public static boolean separated(int firstCenter, int firstHeight,
                                    int secondCenter, int secondHeight, int gap) {
        return Math.abs(secondCenter - firstCenter) >=
                (firstHeight + secondHeight) / 2 + Math.max(0, gap);
    }
}
