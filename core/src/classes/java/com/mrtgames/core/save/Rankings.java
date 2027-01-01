package com.mrtgames.core.save;

import com.mrtgames.core.coop.GameMode;
import java.util.List;
import java.util.function.Consumer;

/** Сетевой обмен выполняет настольный клиент. Результат возвращается в поток меню. */
public interface Rankings {
    record Row(ArcadeScores.Entry entry, boolean mine) {}
    void top(GameMode mode, int size, Consumer<List<Row>> callback);
    boolean enqueue(GameMode mode, int size, ArcadeScores.Entry result);
    default boolean enqueue(GameMode mode,int size,ArcadeScores.Entry result,String runId) {
        return enqueue(mode,size,result);
    }
    void enable(boolean enabled);
}
