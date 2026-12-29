package com.mrtgames.core.coop;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;

/** Диагностика по запросу. Не пишем на диск во время боя и не передаём дополнительные пакеты. */
final class CoopTrace {
    private record Sample(long start, long end, String event, int pilot, int tick, int command, int bytes) {}
    private final ArrayDeque<Sample> samples = new ArrayDeque<>();
    private boolean saved;

    static CoopTrace open() { return Boolean.getBoolean("coop.trace") ? new CoopTrace() : null; }

    synchronized void log(long start,String event,int pilot,int tick,int command,int bytes) {
        if (saved) return;
        if (samples.size() == 60000) samples.removeFirst();
        samples.addLast(new Sample(start,System.nanoTime(),event,pilot,tick,command,bytes));
    }

    static int sequence(byte[] frame) {
        return frame.length >= CoopBattle.HEADER
                ? ByteBuffer.wrap(frame).getInt(CoopBattle.SNAPSHOT_OFFSET) : -1;
    }

    static int tick(byte[] frame) {
        return frame.length >= CoopBattle.HEADER ? ByteBuffer.wrap(frame).getInt(124) : -1;
    }

    // Сопоставляем изменения управления после квантования. Не записываем буквы ника.
    static int key(CoopRoom.Input cmd) {
        if (cmd.x()==1280) return (1<<28) | (cmd.keys()<<10) | cmd.y();
        if (cmd.x()==1279) return -1;
        return (cmd.keys()<<20) | ((cmd.x()/2)<<9) | Math.min(299,cmd.y()/2);
    }

    synchronized void save(int slot) {
        if (saved) return;
        saved=true;
        try {
            var path=Files.createTempFile(Path.of("."),"coop-p"+(slot+1)+"-", ".csv");
            try (var out=Files.newBufferedWriter(path)) {
                out.write("start_ns,end_ns,event,slot,tick,command_or_snapshot,bytes\n");
                for (var s:samples) {
                    out.write(s.start+","+s.end+","+s.event+","+s.pilot+","+s.tick+","+s.command+","+s.bytes);
                    out.newLine();
                }
            }
            System.out.println("Coop trace: "+path);
        } catch (IOException e) {
            System.err.println("Coop trace: "+e.getMessage());
        }
    }
}
