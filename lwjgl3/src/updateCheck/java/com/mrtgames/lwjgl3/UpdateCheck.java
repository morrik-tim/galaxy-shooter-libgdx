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

    private static void retryChecks() throws Exception {
        var attempts=new ArrayList<Integer>();
        int result=UpdateRetry.run(3,()->{
            if (attempts.isEmpty()) UpdateRetry.validate(true,503);
            if (attempts.size()==1) throw new java.io.EOFException();
            return 42;
        },attempts::add);
        if (result!=42 || !attempts.equals(java.util.List.of(2,3))) throw new AssertionError(attempts);
        UpdateRetry.run(2, () -> {
            if (attempts.size() == 2) throw new javax.net.ssl.SSLHandshakeException("Remote host terminated the handshake");
            return true;
        }, attempts::add);
        var invalid = new javax.net.ssl.SSLHandshakeException("certificate");
        invalid.initCause(new java.security.cert.CertificateException());
        try {
            UpdateRetry.run(3, () -> { throw invalid; }, n -> { throw new AssertionError(); });
            throw new AssertionError();
        } catch (javax.net.ssl.SSLHandshakeException expected) {
            if (expected != invalid) throw new AssertionError();
        }
        attempts.clear();
        for (int code : new int[]{403,404,429}) {
            try {
                UpdateRetry.run(3,()->{UpdateRetry.validate(true,code); return 0;},n->{throw new AssertionError();});
                throw new AssertionError();
            } catch (IOException expected) { }
        }
        try {
            UpdateRetry.run(2,()->{throw new HttpTimeoutException("timeout");},attempts::add);
            throw new AssertionError();
        } catch (HttpTimeoutException expected) {
            if (!attempts.equals(java.util.List.of(2))) throw new AssertionError();
        }
        try {
            UpdateRetry.run(3,()->{UpdateTransfer.installer(new ByteArrayInputStream(new byte[3]),
                    OutputStream.nullOutputStream(),3,HASH,n->{}); return 1;},n->{throw new AssertionError();});
            throw new AssertionError();
        } catch (IOException expected) { }
    }

    private static void checkScoreBackup() throws IOException {
        Path root = Files.createTempDirectory("galaxy-profiles-");
        Path backup = Files.createDirectory(root.resolve("backup"));
        String table = "experimental.sav.HARDCORE.scores";
        try {
            Files.writeString(root.resolve(table), "100\t7\tИгрок");
            Files.writeString(root.resolve("other.scores"), "unrelated");
            GitHubUpdateChecker.backupProfiles(root, backup);
            if (Files.mismatch(root.resolve(table), backup.resolve(table)) != -1
                    || Files.exists(backup.resolve("other.scores"))) throw new AssertionError("Leaderboard backup");
        } finally {
            Files.deleteIfExists(backup.resolve(table));
            Files.deleteIfExists(backup.resolve("other.scores"));
            Files.deleteIfExists(root.resolve(table));
            Files.deleteIfExists(root.resolve("other.scores"));
            Files.delete(backup);
            Files.delete(root);
        }
    }

    public static void main(String[] args) throws Exception {
        retryChecks();
        checkScoreBackup();
        for (String channel : new String[]{"experimental","stable"}) {
            boolean lab = channel.equals("experimental");
            System.setProperty("galaxy.releaseChannel", channel);
            com.mrtgames.core.main.GameDataDirectory.loadChannel();
            if (Boolean.getBoolean("galaxy.experimental") != lab ||
                    !com.mrtgames.core.main.GameDataDirectory.profileName().equals(lab ? "experimental.sav" : "progress.sav"))
                throw new AssertionError("Wrong installer channel or profile");
        }
        System.clearProperty("galaxy.releaseChannel");
        var sample = new com.badlogic.gdx.utils.JsonReader().parse("""
            {"tag_name":"lab-v2.10.0","prerelease":true,"assets":[{"name":"Galaxy-Shooter-2.10.0-Setup.exe",
            "size":123,"browser_download_url":"https://github.com/morrik-tim/galaxy-shooter-libgdx/releases/download/lab-v2.10.0/Galaxy-Shooter-2.10.0-Setup.exe"}]}
            """);
        if (GitHubUpdateChecker.parseRelease(sample,false) != null ||
                !GitHubUpdateChecker.parseRelease(sample,true).experimental() ||
                GitHubUpdateChecker.compare("2.10.0","2.9.9") <= 0) throw new AssertionError("Channel filter");
        var stable = new com.badlogic.gdx.utils.JsonReader().parse(sample.toString().replace("lab-v", "v"));
        stable.get("prerelease").set(false);
        if (GitHubUpdateChecker.parseRelease(stable,true) != null ||
                GitHubUpdateChecker.parseRelease(stable,false).experimental() ||
                GitHubUpdateChecker.ignoredKey(true).equals(GitHubUpdateChecker.ignoredKey(false)))
            throw new AssertionError("Stable channel isolation");
        stable.get("prerelease").set(true);
        if (GitHubUpdateChecker.parseRelease(stable,true) != null ||
                GitHubUpdateChecker.parseRelease(stable,false) != null)
            throw new AssertionError("Conflicting tag");
        sample.addChild("draft", new com.badlogic.gdx.utils.JsonValue(true));
        if (GitHubUpdateChecker.parseRelease(sample,true) != null) throw new AssertionError("Draft");
        sample.remove("draft");
        sample.get("assets").child.get("browser_download_url").set("https://example.org/setup.exe");
        try {
            GitHubUpdateChecker.parseRelease(sample,true);
            throw new AssertionError("Unexpected download host accepted");
        } catch (IOException expected) { }
        transfer("abc", HASH, true);
        transfer("ab", HASH, false);
        transfer("abcd", HASH, false);
        transfer("abc", "0".repeat(64), false);
        stalledResponse();
        sessionLock();
        System.out.println("Update checks passed");
    }
}
