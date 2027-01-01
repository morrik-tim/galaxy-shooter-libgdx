using System;
using System.ComponentModel;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Security.Cryptography;
using System.Threading;
using System.Windows;
using System.Windows.Controls;

// Этот процесс работает вне папки игры: Windows Installer может заменить и EXE, и Java.
internal static class UpdateInstaller {
    [STAThread]
    private static void Main(string[] args) {
        new Application { ShutdownMode = ShutdownMode.OnExplicitShutdown };
        if (args.Length == 3 && args[0] == "offer") {
            var ui = new GameWindow("Доступно обновление", "Установлена версия " + args[1] + ". Обновить до " + args[2] + "?");
            using (var input = new StreamReader(Console.OpenStandardInput(), System.Text.Encoding.UTF8)) {
                string notes = input.ReadToEnd().Trim();
                ui.Find<TextBlock>("ReleaseNotesText").Text = notes.Length == 0
                    ? "Описание изменений для этой версии пока не опубликовано." : notes;
            }
            ui.Find<FrameworkElement>("ReleaseNotes").Visibility = Visibility.Visible;
            Environment.ExitCode = 1;
            ui.Button("Primary", "Обновить", delegate { Environment.ExitCode = 0; ui.window.Close(); });
            ui.Button("Secondary", "Позже", ui.window.Close);
            ui.Button("Skip", "Пропустить эту версию", delegate { Environment.ExitCode = 2; ui.window.Close(); });
            ui.window.ShowDialog();
            return;
        }
        if (args.Length == 2 && args[0] == "download") {
            var ui = new GameWindow("Загрузка обновления", "Galaxy Shooter " + args[1]);
            var bar = ui.Find<ProgressBar>("Progress");
            bar.Visibility = Visibility.Visible;
            bool busy = true;
            ui.window.Closing += delegate(object sender, CancelEventArgs e) { e.Cancel = busy; };
            ui.window.ContentRendered += async delegate {
                string line;
                while ((line = await System.Threading.Tasks.Task.Run(() => Console.In.ReadLine())) != null) {
                    int percent;
                    if (int.TryParse(line, out percent)) {
                        if (percent < 0) {
                            bar.Value = 0;
                            ui.Find<TextBlock>("Description").Text = "Повторная загрузка · попытка " + (-percent) + " из 3";
                            continue;
                        }
                        bar.Value = percent;
                        ui.Find<TextBlock>("Description").Text = "Galaxy Shooter " + args[1] + "   ·   " + percent + "%";
                    }
                }
                busy = false;
                ui.window.Close();
            };
            ui.window.ShowDialog();
            return;
        }
        if (args.Length == 2 && args[0] == "error") {
            var ui = new GameWindow("Ошибка обновления", args[1]);
            ui.Button("Primary", "Закрыть", ui.window.Close);
            ui.window.ShowDialog();
            return;
        }
        if (args.Length != 7) return;
        using (var guard = new Mutex(false, @"Local\GalaxyShooterUpdateInstaller")) {
            bool acquired;
            try { acquired = guard.WaitOne(0); }
            catch (AbandonedMutexException) { acquired = true; }
            if (!acquired) {
                File.Delete(args[0]);
                return;
            }
            try { Run(args); }
            finally { guard.ReleaseMutex(); }
        }
    }

    private static void Run(string[] args) {
        var ui = new GameWindow("Установка обновления", "После установки версии " + args[2] + " игра откроется автоматически.");
        ui.RunWork(delegate { Install(args); }, null);
    }

    private static void WaitForExit(string id) {
        if (id == "0") return;
        try {
            using (var game = Process.GetProcessById(int.Parse(id))) {
                if (!game.WaitForExit(30000)) throw new IOException("Закройте Galaxy Shooter и повторите обновление.");
            }
        } catch (ArgumentException) { /* Игра уже завершилась. */ }
    }

    private static System.Collections.Generic.IEnumerable<string> SaveNames() {
        yield return "rec.score";
        yield return "rec.txt";
        yield return "pilot-identity.txt";
        yield return "pilot-career.properties";
        yield return "channel.txt";
        foreach (string profile in new[] { "progress.sav", "experimental.sav", "stable.sav" }) {
            yield return profile;
            foreach (string mode in new[] { "EASY", "NORMAL", "HARDCORE" })
                yield return profile + "." + mode + ".scores";
        }
    }

    internal static void BackupProfile(string root, string backup) {
        Directory.CreateDirectory(backup);
        foreach (string name in SaveNames()) {
            try { File.Copy(Path.Combine(root, name), Path.Combine(backup, name)); }
            catch (FileNotFoundException) { /* Файл ещё не создан. */ }
        }
    }

    // Не затираем более свежую копию. При конфликте оставляем оба файла для восстановления.
    internal static void RestoreProfile(string backup, string root) {
        Directory.CreateDirectory(root);
        bool conflict = false;
        foreach (string name in SaveNames()) {
            string source = Path.Combine(backup, name);
            if (!File.Exists(source)) continue;
            string target = Path.Combine(root, name);
            if (!File.Exists(target)) File.Copy(source, target);
            else if (!System.Linq.Enumerable.SequenceEqual(File.ReadAllBytes(source), File.ReadAllBytes(target)))
                conflict = true;
        }
        if (conflict) throw new IOException("Сохранение изменилось при обновлении. Обе копии сохранены.");
    }

    internal static Process Restart(string launcher, string root) {
        return Process.Start(new ProcessStartInfo(launcher) { WorkingDirectory = root, UseShellExecute = false });
    }

    private static void Install(string[] args) {
        string setup = args[0], root = args[1], version = args[2];
        string launcher = Path.Combine(root, "Galaxy Shooter.exe");
        string backup = Path.Combine(Path.GetTempPath(), "GalaxyShooter-save-" + Guid.NewGuid());
        string log = setup + ".log";
        FileStream session = null;
        bool restoreOnFailure = false;
        try {
            WaitForExit(args[3]);
            WaitForExit(args[4]);
            string id = Guid.ParseExact(args[6], "D").ToString("D");
            string folder = Path.Combine(Path.GetTempPath(), "GalaxyShooter-updater");
            Directory.CreateDirectory(folder);
            session = new FileStream(Path.Combine(folder, id + ".lock"), FileMode.OpenOrCreate,
                                     FileAccess.Write, FileShare.ReadWrite);
            try { session.Lock(0, 1); }
            catch (IOException) { throw new IOException("Игра снова запущена. Закройте её и повторите обновление."); }
            BackupProfile(root, backup);
            // Держим проверенный файл открытым только для чтения до выхода установщика.
            using (var file = File.Open(setup, FileMode.Open, FileAccess.Read, FileShare.Read))
            using (var sha = SHA256.Create()) {
                string hash = BitConverter.ToString(sha.ComputeHash(file)).Replace("-", "");
                if (!hash.Equals(args[5], StringComparison.OrdinalIgnoreCase)) throw new IOException("Не совпала контрольная сумма установщика.");
                // Оболочка jpackage меняет кавычки вокруг INSTALLDIR. Передаём MSI-пакету путь напрямую.
                string msi = setup + ".msi";
                MsiPayload.ExtractMsi(setup, msi);
                var start = new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, "msiexec.exe"),
                    "/i \"" + msi + "\" /quiet /norestart INSTALLDIR=\"" + root + "\" /L*v \"" + log + "\"") { UseShellExecute = false };
                restoreOnFailure = true;
                using (var installer = Process.Start(start)) {
                    installer.WaitForExit();
                    if (installer.ExitCode == 3010) throw new IOException("Для завершения установки перезагрузите Windows.");
                    if (installer.ExitCode != 0) throw new IOException("Код Windows Installer: " + installer.ExitCode + ".");
                }
            }
            if (!File.Exists(launcher) || FileVersionInfo.GetVersionInfo(launcher).ProductVersion != version)
                throw new IOException("В папке игры не найден установленный Galaxy Shooter " + version + ".");
            restoreOnFailure = false;
            RestoreProfile(backup, root);
            session.Dispose();
            session = null;
            using (Restart(launcher, root)) { }
        } catch (Exception ex) {
            string message = ex.Message;
            if (restoreOnFailure) {
                try { RestoreProfile(backup, root); }
                catch (Exception recovery) { message += "\nПроверка сохранений: " + recovery.Message; }
            }
            if (File.Exists(log)) message += "\nЖурнал установки: " + log;
            if (Directory.Exists(backup)) message += "\nПапка резервной копии: " + backup;
            throw new IOException(message, ex);
        } finally {
            if (session != null) session.Dispose();
            try { File.Delete(setup); } catch (IOException) { }
            try { File.Delete(setup + ".msi"); } catch (IOException) { }
        }
        // Удаляем только созданные нами временные файлы после успешного запуска.
        try {
            foreach (string name in SaveNames()) File.Delete(Path.Combine(backup, name));
            Directory.Delete(backup);
            File.Delete(log);
        } catch (IOException) { }
    }
}
