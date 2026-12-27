using System;
using System.IO;

// Проверяем восстановление после MSI без запуска Windows Installer и без доступа к профилю игрока.
internal static class ProfileCheck {
    private static void Main() {
        string work = Path.Combine(Path.GetTempPath(), "GalaxyShooter-check-" + Guid.NewGuid());
        string backup = Path.Combine(work, "backup");
        string root = Path.Combine(work, "test game");
        string profile = Path.Combine(root, "progress.sav");
        string record = Path.Combine(root, "rec.score");
        Directory.CreateDirectory(backup);
        try {
            File.WriteAllText(Path.Combine(backup, "experimental.sav"), "lab");
            File.WriteAllText(Path.Combine(backup, "progress.sav"), "4|12345");
            File.WriteAllText(Path.Combine(backup, "rec.score"), "12345");
            UpdateInstaller.RestoreProfile(backup, root);
            UpdateInstaller.RestoreProfile(backup, root);
            if (File.ReadAllText(profile) != "4|12345" || File.ReadAllText(record) != "12345")
                throw new Exception("Save not restored");
            if (File.ReadAllText(Path.Combine(root,"experimental.sav")) != "lab")
                throw new Exception("Lab profile missing");
            File.WriteAllText(profile, "4|54321");
            File.Delete(record);
            bool conflict = false;
            try { UpdateInstaller.RestoreProfile(backup, root); }
            catch (IOException) { conflict = true; }
            if (!conflict || File.ReadAllText(profile) != "4|54321" || File.ReadAllText(record) != "12345"
                    || File.ReadAllText(Path.Combine(backup, "progress.sav")) != "4|12345")
                throw new Exception("Conflict not preserved");
            Console.WriteLine("Windows profile recovery checks passed");
        } finally {
            foreach (string dir in new[] { root, backup }) {
                if (!Directory.Exists(dir)) continue;
                File.Delete(Path.Combine(dir, "progress.sav"));
                File.Delete(Path.Combine(dir, "experimental.sav"));
                File.Delete(Path.Combine(dir, "rec.score"));
                Directory.Delete(dir);
            }
            Directory.Delete(work);
        }
    }
}
