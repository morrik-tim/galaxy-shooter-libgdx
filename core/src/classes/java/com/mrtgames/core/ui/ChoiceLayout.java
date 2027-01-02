package com.mrtgames.core.ui;

/** Общая сетка трёх предложений: колонки на широком экране, строки на узком. */
public final class ChoiceLayout {
    private ChoiceLayout() {}
    public static int width(int narrow) { return UiLayout.wide()?Math.min(300,(UiLayout.availableWidth()-96)/3):narrow; }
    public static int x(int index) { return UiLayout.wide()?200+(index-1)*(width(338)+20):200; }
    public static int y(int narrow) { return UiLayout.wide()?260:narrow; }
    public static int panelWidth(int narrow) { return UiLayout.wide()?Math.min(1000,UiLayout.availableWidth()-32):narrow; }
}
