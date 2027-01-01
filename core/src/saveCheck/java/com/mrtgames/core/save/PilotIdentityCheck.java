package com.mrtgames.core.save;

import java.nio.file.*;
import java.util.UUID;

public final class PilotIdentityCheck {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("pilot-identity-check");
        Path file=dir.resolve("pilot-identity.txt");
        try {
            String previous=UUID.randomUUID().toString();
            if (!PilotIdentity.load(file,previous).equals(previous)) throw new AssertionError("Migration");
            Files.writeString(dir.resolve("progress.sav"),"test");
            Files.delete(dir.resolve("progress.sav"));
            if (!PilotIdentity.load(file,UUID.randomUUID().toString()).equals(previous))
                throw new AssertionError("Identity changed after save deletion");
            Files.writeString(file,"broken");
            try { PilotIdentity.load(file,""); throw new AssertionError("Silent identity replacement"); }
            catch (IllegalArgumentException expected) { }
            Files.delete(file);
            UUID.fromString(PilotIdentity.load(file,""));
            System.out.println("Pilot identity: creation, migration, persistence and corruption passed");
        } finally { Files.deleteIfExists(file); Files.deleteIfExists(dir); }
    }
}
