package com.mrtgames.lwjgl3;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.mrtgames.core.main.GameVersion;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Проверяет публичный GitHub-релиз и при согласии устанавливает новую версию. */
final class GitHubUpdateChecker {
    private static final URI LATEST_RELEASE_URI = URI.create(
            "https://api.github.com/repos/morrik-tim/galaxy-shooter-libgdx/releases/latest");
    private static final String RELEASE_DOWNLOAD_BASE =
            "https://github.com/morrik-tim/galaxy-shooter-libgdx/releases/download/";
    private static final String IGNORED_VERSION_KEY = "ignored-update-version";
    private static final Pattern VERSION_PATTERN = Pattern.compile("^\\d+\\.\\d+\\.\\d+$");
    private static final Pattern API_DIGEST_PATTERN = Pattern.compile("^sha256:([0-9a-fA-F]{64})$");
    private static final long MAX_INSTALLER_SIZE = 512L * 1024L * 1024L;
    private static final Duration CHECK_TIMEOUT = Duration.ofSeconds(4);
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private GitHubUpdateChecker() {
    }

    /**
     * Возвращает true, если нужно продолжить обычный запуск игры.
     * Проверка выполняется только у установленной версии, не из IDE или Gradle.
     */
    static boolean checkAndUpdate() {
        // Переносная тестовая сборка не должна запускать установщик стабильной версии.
        if (Boolean.getBoolean("galaxy.experimental") || !isInstalledApplication()) return true;

        Release release;
        try {
            release = fetchLatestRelease();
        } catch (Exception exception) {
            // Сбой сети или GitHub не должен мешать запуску игры.
            System.err.println("Не удалось проверить обновления: " + exception.getMessage());
            return true;
        }

        if (release == null || compareVersions(release.version()) <= 0) return true;
        if (release.version().equals(readIgnoredVersion())) return true;

        int choice;
        try {
            choice = askAboutUpdate(release);
        } catch (Exception exception) {
            System.err.println("Не удалось показать предложение обновления: " + exception.getMessage());
            return true;
        }

        if (choice == 2) {
            rememberIgnoredVersion(release.version());
            return true;
        }
        if (choice != 0) return true;

        Path installer = null;
        try {
            String expectedDigest = readExpectedDigest(release);
            installer = downloadWithProgress(release, expectedDigest);
            startUpdateInstaller(installer, release.version(), expectedDigest);
            // Игра не должна оставаться запущенной во время замены файлов установщиком.
            return false;
        } catch (Exception exception) {
            if (installer != null) {
                try {
                    Files.deleteIfExists(installer);
                } catch (IOException ignored) {
                    // Временный файл можно удалить вручную, если Windows его удерживает.
                }
            }
            showDownloadError(release, exception);
            return true;
        }
    }

    /** Запускает независимый от установленной Java процесс и освобождает файлы игры. */
    private static void startUpdateInstaller(Path installer, String version, String expectedDigest) throws Exception {
        Path app = Path.of(GitHubUpdateChecker.class.getProtectionDomain().getCodeSource()
                .getLocation().toURI()).toAbsolutePath().getParent();
        Path root = app.getParent();
        Path launcher = root.resolve("Galaxy Shooter.exe");
        Path source = app.resolve("UpdateInstaller.exe");
        Path cache = Files.createDirectories(Path.of(System.getProperty("java.io.tmpdir"),
                "GalaxyShooter-updater", calculateSha256(source)));
        Path helper = cache.resolve("UpdateInstaller.exe");
        if (!Files.isRegularFile(helper) || Files.mismatch(source, helper) != -1) {
            Path staged = Files.createTempFile(cache, "helper-", ".tmp");
            try {
                Files.copy(source, staged, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Files.move(staged, helper, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(staged);
            }
        }
        ProcessHandle game = ProcessHandle.current();
        long wrapperPid = game.parent().filter(parent -> parent.info().command()
                .map(Path::of).filter(launcher::equals).isPresent()).map(ProcessHandle::pid).orElse(0L);
        new ProcessBuilder(helper.toString(), installer.toString(), root.toString(), version,
                Long.toString(game.pid()), Long.toString(wrapperPid), expectedDigest)
                .directory(cache.toFile()).start();
    }

    /** Читает стабильный релиз и находит установщик текущего формата. */
    private static Release fetchLatestRelease() throws IOException, InterruptedException {
        HttpRequest request = request(LATEST_RELEASE_URI, CHECK_TIMEOUT, "application/vnd.github+json");
        HttpResponse<String> response = HTTP.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200 || !"api.github.com".equalsIgnoreCase(response.uri().getHost())) {
            throw new IOException("GitHub API вернул HTTP " + response.statusCode());
        }

        JsonValue root = new JsonReader().parse(response.body());
        if (root.getBoolean("draft", false) || root.getBoolean("prerelease", false)) return null;

        String tag = root.getString("tag_name", "");
        String version = tag.replaceFirst("(?i)^v", "");
        if (!isValidVersion(version)) return null;

        String installerName = "Galaxy-Shooter-" + version + "-Setup.exe";
        String checksumName = "Galaxy-Shooter-" + version + "-SHA256.txt";
        Asset installer = null;
        Asset checksum = null;
        JsonValue assets = root.get("assets");
        if (assets != null) {
            for (JsonValue asset = assets.child; asset != null; asset = asset.next) {
                String name = asset.getString("name", "");
                if (installerName.equals(name)) installer = readAsset(asset, tag, name);
                if (checksumName.equals(name)) checksum = readAsset(asset, tag, name);
            }
        }
        if (installer == null) throw new IOException("В релизе нет установщика " + installerName);
        return new Release(version, tag, installer, checksum, root.getString("body", ""));
    }

    private static Asset readAsset(JsonValue json, String tag, String name) throws IOException {
        String browserUrl = json.getString("browser_download_url", "");
        URI expectedUri = URI.create(RELEASE_DOWNLOAD_BASE + tag + "/" + name);
        if (!expectedUri.toString().equals(browserUrl)) {
            throw new IOException("Ссылка на файл релиза не совпадает с ожидаемым адресом GitHub");
        }
        long size = json.getLong("size", -1L);
        return new Asset(name, expectedUri, size, json.getString("digest", ""));
    }

    /** Берёт SHA-256 из метаданных GitHub либо из checksum-файла этого релиза. */
    private static String readExpectedDigest(Release release) throws IOException, InterruptedException {
        Matcher apiDigest = API_DIGEST_PATTERN.matcher(release.installer().digest());
        if (apiDigest.matches()) return apiDigest.group(1).toLowerCase(Locale.ROOT);
        if (!release.installer().digest().isBlank()) {
            throw new IOException("GitHub вернул SHA-256 в неизвестном формате");
        }
        if (release.checksum() == null) throw new IOException("В релизе нет файла SHA-256");

        HttpRequest request = request(release.checksum().downloadUri(), CHECK_TIMEOUT, "text/plain");
        HttpResponse<String> response = HTTP.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200 || isUntrustedGitHubHost(response.uri().getHost())) {
            throw new IOException("Не удалось скачать SHA-256 из GitHub");
        }
        if (response.body().length() > 8192) throw new IOException("Файл SHA-256 слишком велик");

        Pattern checksumLine = Pattern.compile("(?m)^([0-9a-fA-F]{64})\\s+\\*?"
                + Pattern.quote(release.installer().name()) + "\\s*$");
        Matcher matcher = checksumLine.matcher(response.body());
        if (!matcher.find()) throw new IOException("В файле релиза не найден SHA-256 установщика");
        return matcher.group(1).toLowerCase(Locale.ROOT);
    }

    /** Показывает ход загрузки, чтобы большой установщик не выглядел зависшим. */
    private static Path downloadWithProgress(Release release, String expectedDigest) throws Exception {
        Process dialog = window("download", release.version()).start();
        try (var progress = new java.io.PrintWriter(dialog.getOutputStream(), true)) {
            return downloadInstaller(release, expectedDigest, progress::println);
        } finally {
            dialog.waitFor();
        }
    }

    private static ProcessBuilder window(String... arguments) throws Exception {
        Path jar = Path.of(GitHubUpdateChecker.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var command = new java.util.ArrayList<String>();
        command.add(jar.resolveSibling("UpdateInstaller.exe").toString());
        java.util.Collections.addAll(command, arguments);
        return new ProcessBuilder(command);
    }

    private static Path downloadInstaller(Release release, String expectedDigest, IntConsumer reportProgress)
            throws IOException, InterruptedException {
        Asset asset = release.installer();
        if (asset.size() <= 0 || asset.size() > MAX_INSTALLER_SIZE) {
            throw new IOException("Размер установщика в релизе выглядит неверным");
        }

        Path destination = Files.createTempFile("Galaxy-Shooter-" + release.version() + "-", "-Setup.exe");
        boolean complete = false;
        try {
            HttpRequest request = request(asset.downloadUri(), Duration.ofMinutes(10), "application/octet-stream");
            HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200 || isUntrustedGitHubHost(response.uri().getHost())) {
                try (InputStream body = response.body()) {
                    body.transferTo(OutputStream.nullOutputStream());
                }
                throw new IOException("GitHub вернул HTTP " + response.statusCode() + " при загрузке установщика");
            }

            long total = 0;
            int lastPercent = -1;
            try (InputStream input = response.body(); OutputStream output = Files.newOutputStream(destination)) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > asset.size()) {
                        throw new IOException("Размер скачанного установщика превышает размер релиза");
                    }
                    output.write(buffer, 0, read);
                    // Последний процент показываем после проверки контрольной суммы.
                    int percent = (int) Math.min(99, total * 100 / asset.size());
                    if (percent != lastPercent) {
                        reportProgress.accept(percent);
                        lastPercent = percent;
                    }
                }
            }

            if (total != asset.size()) throw new IOException("Установщик скачан не полностью");
            String actualDigest = calculateSha256(destination);
            if (!actualDigest.equalsIgnoreCase(expectedDigest)) {
                throw new IOException("Контрольная сумма установщика не совпала; запуск отменён");
            }
            reportProgress.accept(100);
            complete = true;
            return destination;
        } finally {
            if (!complete) Files.deleteIfExists(destination);
        }
    }

    private static String calculateSha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file)) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("В Java не найден SHA-256", exception);
        }
    }

    private static HttpRequest request(URI uri, Duration timeout, String accept) {
        return HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("User-Agent", "Galaxy-Shooter-Updater/" + GameVersion.VERSION)
                .header("Accept", accept)
                .GET()
                .build();
    }

    private static boolean isUntrustedGitHubHost(String host) {
        return !"github.com".equalsIgnoreCase(host)
                && !"release-assets.githubusercontent.com".equalsIgnoreCase(host)
                && !"objects.githubusercontent.com".equalsIgnoreCase(host);
    }

    /** Определяет установку jpackage по расположению JAR внутри папки app. */
    private static boolean isInstalledApplication() {
        try {
            Path codePath = Path.of(GitHubUpdateChecker.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI()).toAbsolutePath().normalize();
            Path containingDirectory = Files.isDirectory(codePath) ? codePath : codePath.getParent();
            return containingDirectory != null && containingDirectory.getFileName() != null
                    && containingDirectory.getFileName().toString().equalsIgnoreCase("app");
        } catch (Exception exception) {
            return false;
        }
    }

    private static int askAboutUpdate(Release release) throws Exception {
        Process offer = window("offer", GameVersion.VERSION, release.version()).start();
        try (var input = offer.getOutputStream()) {
            input.write(release.notes().getBytes(StandardCharsets.UTF_8));
        }
        return offer.waitFor();
    }

    private static String readIgnoredVersion() {
        try {
            return Preferences.userNodeForPackage(GitHubUpdateChecker.class)
                    .get(IGNORED_VERSION_KEY, "");
        } catch (RuntimeException exception) {
            return "";
        }
    }

    private static void rememberIgnoredVersion(String version) {
        try {
            Preferences preferences = Preferences.userNodeForPackage(GitHubUpdateChecker.class);
            preferences.put(IGNORED_VERSION_KEY, version);
            preferences.flush();
        } catch (Exception exception) {
            System.err.println("Не удалось сохранить выбор пропуска версии: " + exception.getMessage());
        }
    }

    private static void showDownloadError(Release release, Exception exception) {
        String message = "Не удалось установить обновление. Игра продолжит запускаться с текущей версией.\n\n"
                + exception.getMessage() + "\n\nСтраница релиза: "
                + "https://github.com/morrik-tim/galaxy-shooter-libgdx/releases/tag/" + release.tag();
        try {
            window("error", message).start().waitFor();
        } catch (Exception dialogException) {
            System.err.println(message);
        }
    }

    private static boolean isValidVersion(String version) {
        if (!VERSION_PATTERN.matcher(version).matches()) return false;
        try {
            for (String part : version.split("\\.")) Long.parseLong(part);
            return true;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    /** Сравнивает три числовые части версии, а не строки лексикографически. */
    private static int compareVersions(String first) {
        String[] firstParts = first.split("\\.");
        String[] secondParts = GameVersion.VERSION.split("\\.");
        for (int index = 0; index < 3; index++) {
            int comparison = Long.compare(Long.parseLong(firstParts[index]), Long.parseLong(secondParts[index]));
            if (comparison != 0) return comparison;
        }
        return 0;
    }

    private record Release(String version, String tag, Asset installer, Asset checksum, String notes) {
    }

    private record Asset(String name, URI downloadUri, long size, String digest) {
    }
}
