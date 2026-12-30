package com.mrtgames.core.diagnostics;

import com.mrtgames.core.network.RelayConnection;
import com.mrtgames.core.coop.GameDataDirectory;
import com.mrtgames.core.coop.Diagnostics;
import com.mrtgames.core.coop.GameVersion;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/** В сеть уходит только структурированная сигнатура, никогда не файл диагностики. */
public final class CrashQueue {
    private static final Path DIR=GameDataDirectory.resolve("crash-queue");
    private static final Pattern PACKET=Pattern.compile(
            "[a-f0-9]{32}\\t(lab|stable)\\t[0-9]{1,4}(?:\\.[0-9]{1,4}){2}\\t[A-Za-z0-9_$]{1,80}"
            +"\\tcom\\.mrtgames\\.[A-Za-z0-9_$.]{1,150}:[0-9]{1,7}"
            +"\\t[A-Za-z0-9_.-]{1,48}\\t[A-Za-z0-9_.-]{1,24}\\t[A-Za-z0-9_.-]{1,24}");
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r -> {
        var thread=new Thread(r,"crash-upload");
        thread.setDaemon(true);
        return thread;
    });

    public CrashQueue() {
        worker.scheduleWithFixedDelay(this::flush,8,60,TimeUnit.SECONDS);
    }

    public static void record(Throwable failure) {
        if (!Diagnostics.automatic) return;
        try {
            Throwable root=failure;
            for (int i=0;i<7 && root.getCause()!=null;i++) root=root.getCause();
            String location=null;
            for (var frame:root.getStackTrace()) {
                if (!frame.getClassName().startsWith("com.mrtgames.")) continue;
                location=frame.getClassName()+":"+Math.max(0,frame.getLineNumber());
                break;
            }
            if (location==null) return;
            String id=UUID.randomUUID().toString().replace("-","");
            String packet=String.join("\t",id,Boolean.getBoolean("galaxy.experimental")?"lab":"stable",
                    GameVersion.VERSION,root.getClass().getSimpleName(),location,
                    safe(System.getProperty("os.name","unknown")),
                    safe(System.getProperty("os.arch","unknown")),
                    safe(System.getProperty("java.version","unknown")));
            if (!PACKET.matcher(packet).matches()) return;
            Files.createDirectories(DIR);
            try (var files=Files.list(DIR)) {
                if (files.limit(12).count()>=12) return;
            }
            Path path = DIR.resolve(id + ".pending");
            Files.writeString(path, packet, StandardOpenOption.CREATE_NEW);
            // Основной обработчик очереди к моменту сбоя уже может быть остановлен.
            var upload = new Thread(() -> {
                try {
                    send(path, packet);
                } catch (Exception offline) {
                    // Без подтверждения файл останется до следующего запуска.
                }
            }, "crash-final-upload");
            upload.setDaemon(true);
            upload.start();
        } catch (IOException | RuntimeException | LinkageError ignored) {
            // Очередь не должна мешать завершению игры.
        }
    }

    private static String safe(String value) {
        String normalized=value.replaceAll("[^A-Za-z0-9_.-]", "_");
        return normalized.isEmpty() ? "unknown" : normalized.substring(0,Math.min(48,normalized.length()));
    }

    private void flush() {
        if (!Diagnostics.automatic) return;
        try (var files=Files.newDirectoryStream(DIR,"*.pending")) {
            for (var path:files) {
                if (!Diagnostics.automatic || worker.isShutdown()) return;
                if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS) || Files.size(path)>512) continue;
                String packet=Files.readString(path);
                if (!PACKET.matcher(packet).matches()) continue;
                String id=packet.substring(0,32);
                if (!path.getFileName().toString().equals(id+".pending")) continue;
                send(path, packet);
                return;
            }
        } catch (Exception offline) {
            // Повторяем с тем же идентификатором после восстановления связи.
        }
    }

    private static void send(Path path, String packet) throws Exception {
        if (!Diagnostics.automatic || Thread.currentThread().isInterrupted()) return;
        try (var socket = RelayConnection.open()) {
            if (!Diagnostics.automatic || Thread.currentThread().isInterrupted()) return;
            var out = socket.getOutputStream();
            out.write(("GSC100000000" + packet + "\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
            var reply = socket.getInputStream().readNBytes(33);
            if ((packet.substring(0, 32) + "\n").equals(new String(reply, StandardCharsets.US_ASCII)))
                Files.deleteIfExists(path);
        }
    }

    public void close() { worker.shutdownNow(); }
}
