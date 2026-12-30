package com.mrtgames.core.coop;

import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.entities.player.Player.Recovery;
import com.mrtgames.core.simulation.CombatClock;

import java.io.DataOutput;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Четыре независимых состояния защиты. Индекс записи всегда совпадает со слотом пилота. */
final class CoopFeedback {
    static final int BYTES=4*(1+Integer.BYTES);
    private static final Recovery[] TYPES=Recovery.values();
    private static final int RATE=CombatClock.TICKS_PER_SECOND;
    private static final long SECOND=1_000_000_000L;

    private final Recovery[] type=new Recovery[4];
    private final long[] age=new long[4];
    final GameFrame.Impact camera=new GameFrame.Impact();

    // Повторяем начало события весь срок защиты, в том числе после смертельного удара.
    static void write(DataOutput out,Player[] pilots,int tick) throws IOException {
        for (int i=0;i<4;i++) {
            var pilot=pilots[i];
            long elapsed=pilot==null?-1:pilot.recoveryElapsedNanos();
            if (elapsed<0 || elapsed>=Player.DAMAGE_FEEDBACK_DURATION_NANOS) {
                out.writeByte(Recovery.NONE.ordinal());
                out.writeInt(0);
            } else {
                int ticks=(int)((elapsed*RATE+SECOND/2)/SECOND);
                out.writeByte(pilot.recovery().ordinal());
                out.writeInt(tick-ticks);
            }
        }
    }

    void read(ByteBuffer in,int tick,int local) {
        for (int i=0;i<4;i++) {
            int id=in.get()&255;
            int ticks=tick-in.getInt();
            long elapsed=ticks*SECOND/RATE;
            type[i]=id<TYPES.length && ticks>=0 && elapsed<Player.DAMAGE_FEEDBACK_DURATION_NANOS
                    ? TYPES[id] : Recovery.NONE;
            age[i]=type[i]==Recovery.NONE?-1:elapsed;
        }
        // Все модели используют свой возраст попадания, камера — только локальный.
        boolean hit=type[local]==Recovery.ARMOR || type[local]==Recovery.HULL;
        camera.update(hit?age[local]:-1L);
    }

    long age(int slot) { return age[slot]; }
    Recovery type(int slot) { return type[slot]; }
}
