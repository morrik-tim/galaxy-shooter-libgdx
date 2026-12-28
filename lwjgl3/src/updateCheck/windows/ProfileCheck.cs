using System;
using System.IO;

// Проверяем восстановление после MSI без запуска Windows Installer и без доступа к профилю игрока.
internal static class ProfileCheck {
    private static void Main() {
        // Копия проверки играет роль лаунчера. Ей доступны только восстановленные данные теста.
        string executable = System.Reflection.Assembly.GetExecutingAssembly().Location;
        if (Path.GetFileName(executable) == "Galaxy Shooter.exe") {
            if (Directory.GetCurrentDirectory() != Path.GetDirectoryName(executable)
                    || File.ReadAllText("progress.sav") != "4|12345"
                    || !File.ReadAllText("experimental.sav.HARDCORE.scores").Contains("Пилот"))
                Environment.Exit(1);
            return;
        }
        string work = Path.Combine(Path.GetTempPath(), "GalaxyShooter-check-" + Guid.NewGuid());
        string backup = Path.Combine(work, "backup");
        string root = Path.Combine(work, "test game");
        string profile = Path.Combine(root, "progress.sav");
        string record = Path.Combine(root, "rec.score");
        var tables = new System.Collections.Generic.List<string>();
        Directory.CreateDirectory(root);
        try {
            foreach (var slot in new[] { "progress", "experimental", "stable" })
                foreach (var level in new[] { "EASY", "NORMAL", "HARDCORE" }) {
                    string name = slot + ".sav." + level + ".scores";
                    tables.Add(name);
                    File.WriteAllText(Path.Combine(root, name), "42\t11\tПилот " + name);
                }
            UpdateInstaller.BackupProfile(root, backup);
            foreach (string name in tables) File.Delete(Path.Combine(root, name));
            File.WriteAllText(Path.Combine(backup, "experimental.sav"), "lab");
            File.WriteAllText(Path.Combine(backup, "progress.sav"), "4|12345");
            File.WriteAllText(Path.Combine(backup, "rec.score"), "12345");
            UpdateInstaller.RestoreProfile(backup, root);
            UpdateInstaller.RestoreProfile(backup, root);
            if (File.ReadAllText(profile) != "4|12345" || File.ReadAllText(record) != "12345")
                throw new Exception("Save not restored");
            if (File.ReadAllText(Path.Combine(root,"experimental.sav")) != "lab")
                throw new Exception("Lab profile missing");
            foreach (string name in tables)
                if (File.ReadAllText(Path.Combine(root, name)) != "42\t11\tПилот " + name)
                    throw new Exception("Lost leaderboard: " + name);
            string launcher = Path.Combine(root, "Galaxy Shooter.exe");
            File.Copy(executable, launcher);
            using (var child = UpdateInstaller.Restart(launcher, root)) {
                if (!child.WaitForExit(10000) || child.ExitCode != 0)
                    throw new Exception("Test launcher did not see restored files");
            }
            File.WriteAllText(Path.Combine(root, tables[0]), "new score");
            File.WriteAllText(profile, "4|54321");
            File.Delete(record);
            bool conflict = false;
            try { UpdateInstaller.RestoreProfile(backup, root); }
            catch (IOException) { conflict = true; }
            if (!conflict || File.ReadAllText(Path.Combine(root, tables[0])) != "new score"
                    || File.ReadAllText(profile) != "4|54321" || File.ReadAllText(record) != "12345"
                    || File.ReadAllText(Path.Combine(backup, "progress.sav")) != "4|12345")
                throw new Exception("Conflict not preserved");
            Console.WriteLine("Windows profile recovery checks passed");
        } finally {
            foreach (string dir in new[] { root, backup }) {
                if (!Directory.Exists(dir)) continue;
                foreach (string name in tables) File.Delete(Path.Combine(dir, name));
                File.Delete(Path.Combine(dir, "Galaxy Shooter.exe"));
                File.Delete(Path.Combine(dir, "progress.sav"));
                File.Delete(Path.Combine(dir, "experimental.sav"));
                File.Delete(Path.Combine(dir, "rec.score"));
                Directory.Delete(dir);
            }
            Directory.Delete(work);
        }
    }
}
