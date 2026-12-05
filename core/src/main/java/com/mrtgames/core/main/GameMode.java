package com.mrtgames.core.main;

/** Сложность забега, схема управления и ограничения на боезапас и броню. */
public enum GameMode {
    EASY("EASY", -1, 0, 0, 0, 0),
    NORMAL("NORMAL", -1, 0, 0, 0, 0),
    HARDCORE("HARDCORE", 160, 1, 240, 40, 3),
    MOUSE_TEST("MOUSE TEST", -1, 0, 0, 0, 0);

    private final String displayName;
    private final int startingAmmo;
    private final int startingArmor;
    private final int maxAmmo;
    private final int ammoPickupAmount;
    private final int maxArmor;

    GameMode(String displayName, int startingAmmo, int startingArmor, int maxAmmo,
            int ammoPickupAmount, int maxArmor) {
        this.displayName = displayName;
        this.startingAmmo = startingAmmo;
        this.startingArmor = startingArmor;
        this.maxAmmo = maxAmmo;
        this.ammoPickupAmount = ammoPickupAmount;
        this.maxArmor = maxArmor;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getStartingAmmo() {
        return startingAmmo;
    }

    public int getStartingArmor() {
        return startingArmor;
    }

    public int getMaxAmmo() {
        return maxAmmo;
    }

    public int getAmmoPickupAmount() {
        return ammoPickupAmount;
    }

    public int getMaxArmor() {
        return maxArmor;
    }

    public boolean hasLimitedAmmo() {
        return this == HARDCORE;
    }

    /** Переключает сложность по кругу: обычный режим, хардкор, лёгкий и тестовый режимы. */
    public GameMode next() {
        return switch (this) {
            case NORMAL -> HARDCORE;
            case HARDCORE -> EASY;
            case EASY -> MOUSE_TEST;
            case MOUSE_TEST -> NORMAL;
        };
    }
}
