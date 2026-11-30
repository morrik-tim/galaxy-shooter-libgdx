package com.mrtgames.core.util;

/** Общие константы и доступ к монотонным часам для измерения интервалов. */
public class Time {
    /** Число наносекунд в одной секунде. */
    public static final long SECOND = 1000000000L;

    /** Возвращает монотонное время JVM; подходит для таймеров, но не для календарных дат. */
    public static long get() {
        return System.nanoTime();
    }
}
