package com.mrtgames.core.coop;

import com.mrtgames.core.screens.settings.GameSettings;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** Локальный доступ разработчика: Lab + точный admin + подпись Ed25519. */
public final class DeveloperAccess {
    private static final String PAYLOAD = "galaxy-shooter-debug-v1";
    private static final String PUBLIC_KEY = "MCowBQYDK2VwAyEAmELNHvimof2E+5LmX0YOKy+Sq1/4kNY9Csw4/+D2K14=";

    private DeveloperAccess() {}

    public static boolean enabled() {
        return BuildChannel.isPreRelease() && adminAuthorized();
    }

    public static boolean adminAuthorized() {
        return "admin".equals(GameSettings.pilotName()) && validSignature();
    }

    public static boolean isPreReleaseAdmin() {
        return BuildChannel.isPreRelease() && adminAuthorized();
    }

    public static boolean validSignature() {
        String signature = System.getenv("GALAXY_DEBUG_SIGNATURE");
        if (signature == null || signature.isBlank()) signature = readLocalEnv();
        if (signature == null || signature.isBlank()) return false;
        try {
            var key = KeyFactory.getInstance("Ed25519").generatePublic(
                    new X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY)));
            var verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(key);
            verifier.update(PAYLOAD.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signature.trim()));
        } catch (Exception ignored) { return false; }
    }

    private static String readLocalEnv() {
        try {
            Path file = Path.of(System.getProperty("user.home"), ".galaxy-shooter", "developer.env");
            if (!Files.isRegularFile(file)) return "";
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8))
                if (line.startsWith("GALAXY_DEBUG_SIGNATURE="))
                    return line.substring("GALAXY_DEBUG_SIGNATURE=".length()).trim();
        } catch (Exception ignored) { }
        return "";
    }
}
