package com.mrtgames.core.coop;

/** Интервалы между показами новых тактов на клиенте. Не требуют общих часов с хостом. */
final class SnapshotTiming {
    private static final double STEP=1.0/60;
    private int lastTick=-1;
    private double age, interval, jitter;

    // Возвращает true, когда старые координаты уже нельзя использовать для плавного перехода.
    boolean advance(int tick,double delta,boolean reset) {
        age+=delta;
        int ticks=tick-lastTick;
        if (reset || lastTick<0 || ticks<0 || ticks>21 || ticks>0 && age>.35) {
            lastTick=tick;
            age=jitter=0;
            interval=2*STEP;
            return true;
        }
        if (ticks==0) return false;
        // Одна задержка с последующей пачкой снимков не должна раскачать прогноз.
        double sample=Math.min(.1,Math.max(STEP,age));
        jitter+=(Math.abs(sample-interval)-jitter)*.125;
        interval+=(sample-interval)*.125;
        lastTick=tick;
        age=0;
        return false;
    }

    int leadTicks() {
        return Math.max(2,Math.min(6,(int)Math.round((interval+jitter)/STEP)));
    }

    float blendSeconds() {
        return (float)Math.min(.08,interval+jitter*.5);
    }
}
