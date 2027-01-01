package com.mrtgames.core.save;

/** Версия 1 согласованных правил CAREER-RULES.md. Не изменяет исходные результаты. */
public final class CareerRating {
    public static final int VERSION=1;
    private static final long[] THRESHOLDS={0,250,1000,3000,10000};
    private CareerRating() {}

    public static long points(PilotCareer.Result result) {
        long contribution=(long)result.kills()+25L*result.bosses()+20L*result.rescues();
        int difficulty=switch(result.mode()) { case EASY -> 3; case NORMAL -> 4; case HARDCORE -> 6; };
        // 120 секунд при 60 тактах/с. Целочисленный расчёт одинаков на всех платформах.
        return contribution*difficulty*Math.min(7200,result.ticks())/(4L*7200);
    }

    public static int rank(long points) {
        int rank=0;
        while(rank+1<THRESHOLDS.length && points>=THRESHOLDS[rank+1]) rank++;
        return rank;
    }

    public static long toNextRank(long points) {
        int rank=rank(points);
        return rank==THRESHOLDS.length-1 ? 0 : THRESHOLDS[rank+1]-Math.max(0,points);
    }

    /** Натиск, боссы, спасение, живучесть, продвижение, результативность. NaN означает отсутствие данных. */
    public static double[] radar(PilotCareer.Totals totals,boolean cooperative) {
        double[] axes=new double[6];
        java.util.Arrays.fill(axes,Double.NaN);
        if(totals.ticks()<7200) return axes;
        double minutes=totals.ticks()/3600.0;
        axes[0]=unit(totals.kills()/minutes/20);
        axes[1]=unit(totals.bosses()*10/minutes/3);
        if(cooperative) axes[2]=unit(totals.rescues()*10/minutes/3);
        axes[3]=unit(minutes/(totals.deaths()+1.0)/15);
        axes[4]=unit(totals.wave()/50.0);
        axes[5]=unit(totals.score()/minutes/100);
        return axes;
    }
    private static double unit(double value) { return Math.max(0,Math.min(1,value)); }
}
