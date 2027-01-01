package com.mrtgames.core.coop;

import java.io.IOException;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/** Изолированные пакеты обоих каналов, включая несовпадающий выбор обновлений. */
public final class BuildChannelCheck {
    private BuildChannelCheck() {}

    public static void main(String[] args) throws Exception {
        String oldExperimental = System.getProperty("galaxy.experimental");
        String oldReleaseChannel = System.getProperty("galaxy.releaseChannel");
        try {
            if (args.length > 0) {
                check(BuildChannel.isPreRelease() == "experimental".equals(args[0]),
                        "Канал сгенерированных ресурсов");
            }
            for (String metadata : new String[] {"stable", "experimental", "unknown", ""}) {
                for (boolean selectedLab : new boolean[] {false, true}) {
                    System.setProperty("galaxy.experimental", Boolean.toString(selectedLab));
                    System.setProperty("galaxy.releaseChannel", selectedLab ? "experimental" : "stable");
                    verifyPackage(metadata);
                }
            }
            System.out.println("BuildChannelCheck OK: Stable/Lab, подписи, смена обновлений, неизвестные метаданные");
        } finally {
            restore("galaxy.experimental", oldExperimental);
            restore("galaxy.releaseChannel", oldReleaseChannel);
        }
    }

    private static void verifyPackage(String metadata) throws Exception {
        Path root = Files.createTempDirectory("galaxy-build-channel-");
        try {
            for (Class<?> type : new Class<?>[] {BuildChannel.class, GameVersion.class, BuildInfo.class}) {
                String name = type.getName().replace('.', '/') + ".class";
                Path target = root.resolve(name);
                Files.createDirectories(target.getParent());
                try (var input = type.getResourceAsStream("/" + name)) {
                    if (input == null) throw new IOException("Не найден класс " + name);
                    Files.copy(input, target);
                }
            }
            Path resources = Files.createDirectories(root.resolve("com/mrtGames/res"));
            Files.writeString(resources.resolve("version.txt"), "3.0.9\n");
            Files.writeString(resources.resolve("build-info.properties"),
                    "version=3.0.9\nchannel=" + (metadata.equals("experimental") ? "experimental" : "stable")
                            + "\ncompatibilityVersion=1\n");
            try (var loader = new URLClassLoader(new java.net.URL[] {root.toUri().toURL()},
                    ClassLoader.getPlatformClassLoader())) {
                var channel = loader.loadClass(BuildChannel.class.getName());
                var version = loader.loadClass(GameVersion.class.getName());
                boolean lab = "experimental".equals(metadata);
                String expected = "3.0.9 " + (lab ? "Pre-release" : "Release");
                check(channel.getMethod("isPreRelease").invoke(null).equals(lab), "Канал " + metadata);
                check(version.getMethod("displayVersion").invoke(null).equals(expected), "Подпись " + metadata);
                System.setProperty("galaxy.experimental", Boolean.toString(!lab));
                System.setProperty("galaxy.releaseChannel", lab ? "stable" : "experimental");
                check(channel.getMethod("isPreRelease").invoke(null).equals(lab), "Неизменяемый канал");
                check(version.getMethod("displayVersion").invoke(null).equals(expected), "Неизменяемая подпись");
            }
        } finally {
            try (var files = Files.walk(root)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }

    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key);
        else System.setProperty(key, value);
    }
}
