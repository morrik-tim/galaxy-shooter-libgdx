package com.mrtgames.core.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.http.HttpTimeoutException;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

/** Тайм-аут запроса с ofInputStream не ограничивает ожидание очередного блока тела ответа. */
final class UpdateTransfer {
    private UpdateTransfer() {}

    static void installer(InputStream input, OutputStream output, long size, String expected,
                          IntConsumer progress) throws IOException {
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        long bytes = copy(input, new DigestOutputStream(output, sha), size, Duration.ofSeconds(30),
                Duration.ofMinutes(10), progress);
        if (bytes != size) throw new java.io.EOFException("Установщик скачан не полностью");
        if (!HexFormat.of().formatHex(sha.digest()).equalsIgnoreCase(expected)) {
            throw new IOException("Контрольная сумма установщика не совпала. Запуск отменён");
        }
    }

    static long copy(InputStream input, OutputStream output, long limit, Duration idle,
                     Duration total, IntConsumer progress) throws IOException {
        var timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Galaxy download timeout");
            t.setDaemon(true);
            return t;
        });
        long start = System.nanoTime();
        class Watchdog implements Runnable {
            volatile long last = start;
            volatile boolean expired;
            public void run() {
                long now = System.nanoTime();
                if (now - last < idle.toNanos() && now - start < total.toNanos()) return;
                expired = true;
                try { input.close(); } catch (IOException ignored) { }
            }
        }
        var watchdog = new Watchdog();
        long interval = Math.max(1, Math.min(250, idle.toMillis() / 4));
        timer.scheduleAtFixedRate(watchdog, interval, interval, TimeUnit.MILLISECONDS);
        try {
            byte[] buffer = new byte[32768];
            long count = 0;
            int lastPercent = -1;
            for (int n; (n = input.read(buffer)) != -1;) {
                if (watchdog.expired) break;
                watchdog.last = System.nanoTime();
                count += n;
                if (count > limit) throw new IOException("Размер ответа GitHub превышает допустимый");
                output.write(buffer, 0, n);
                int percent = (int) Math.min(99, count * 100 / limit);
                if (percent != lastPercent) progress.accept(percent);
                lastPercent = percent;
            }
            if (!watchdog.expired) return count;
        } catch (IOException e) {
            if (!watchdog.expired) throw e;
        } finally {
            timer.shutdownNow();
        }
        throw new HttpTimeoutException("Загрузка прервана по тайм-ауту. Проверьте подключение к сети.");
    }
}
