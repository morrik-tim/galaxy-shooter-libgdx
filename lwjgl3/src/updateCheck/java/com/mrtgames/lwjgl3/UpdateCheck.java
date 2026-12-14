package com.mrtgames.lwjgl3;

import java.io.*;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Проверяем обрыв, подмену, зависание ответа и конкурирующий запуск на локальных данных. */
public final class UpdateCheck {
    private static final String HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    private static void transfer(String data, String digest, boolean valid) throws IOException {
        var result = new ByteArrayOutputStream();
        var progress = new ArrayList<Integer>();
        try {
            var input = new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8));
            UpdateTransfer.installer(input, result, 3, digest, progress::add);
            if (!valid || !result.toString(StandardCharsets.UTF_8).equals(data)
                    || !progress.equals(java.util.List.of(99))) throw new AssertionError(data);
        } catch (IOException e) {
            if (valid) throw e;
        }
    }

    private static void stalledResponse() throws IOException {
        var release = new CountDownLatch(1);
        InputStream stalled = new InputStream() {
            public int read() throws IOException {
                try {
                    if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Загрузка зависла");
                    return -1;
                } catch (InterruptedException e) {
                    throw new IOException(e);
                }
            }
            public void close() { release.countDown(); }
        };
        try (stalled) {
            UpdateTransfer.copy(stalled, OutputStream.nullOutputStream(), 3,
                    Duration.ofMillis(200), Duration.ofSeconds(3), n -> {});
            throw new AssertionError("Зависший ответ принят");
        } catch (HttpTimeoutException expected) {
            if (release.getCount() != 0) throw new AssertionError();
        }
    }

    private static void sessionLock() throws IOException {
        String id = UUID.randomUUID().toString();
        try (var first = Lwjgl3Launcher.openSession(id); var other = Lwjgl3Launcher.openSession(id)) {
            try (var lock = first.tryLock(0, 1, false)) {
                if (lock == null) throw new AssertionError();
                try {
                    if (other.tryLock(0, 1, false) != null) throw new AssertionError("Два владельца профиля");
                } catch (java.nio.channels.OverlappingFileLockException expected) {
                    // Одна JVM сообщает об уже захваченной области исключением.
                }
            }
            try (var next = other.tryLock(0, 1, false)) {
                if (next == null) throw new AssertionError("Профиль не освобождён");
            }
        } finally {
            Files.deleteIfExists(Path.of(System.getProperty("java.io.tmpdir"), "GalaxyShooter-updater", id + ".lock"));
        }
    }

    public static void main(String[] args) throws Exception {
        transfer("abc", HASH, true);
        transfer("ab", HASH, false);
        transfer("abcd", HASH, false);
        transfer("abc", "0".repeat(64), false);
        stalledResponse();
        sessionLock();
        System.out.println("Update checks passed");
    }
}
