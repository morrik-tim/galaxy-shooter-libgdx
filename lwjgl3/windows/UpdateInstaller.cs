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
        if (args.Length != 6) return;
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

    private static void Install(string[] args) {
        string setup = args[0], root = args[1], version = args[2];
        string launcher = Path.Combine(root, "Galaxy Shooter.exe");
        string backup = Path.Combine(Path.GetTempPath(), "GalaxyShooter-save-" + Guid.NewGuid());
        string log = setup + ".log";
        try {
            WaitForExit(args[3]);
            WaitForExit(args[4]);
            Directory.CreateDirectory(backup);
            foreach (string name in new[] { "rec.score", "progress.sav" }) {
                string path = Path.Combine(root, name);
                if (File.Exists(path)) File.Copy(path, Path.Combine(backup, name));
            }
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
                using (var installer = Process.Start(start)) {
                    installer.WaitForExit();
                    if (installer.ExitCode == 3010) throw new IOException("Для завершения установки перезагрузите Windows.");
                    if (installer.ExitCode != 0) throw new IOException("Код Windows Installer: " + installer.ExitCode + ".");
                }
            }
            if (!File.Exists(launcher) || FileVersionInfo.GetVersionInfo(launcher).ProductVersion != version)
                throw new IOException("В папке игры не найден установленный Galaxy Shooter " + version + ".");
            foreach (var path in Directory.GetFiles(backup)) {
                var target = Path.Combine(root, Path.GetFileName(path));
                if (!File.Exists(target)) File.Copy(path, target);
            }
            Process.Start(new ProcessStartInfo(launcher) { WorkingDirectory = root, UseShellExecute = false });
        } catch (Exception ex) {
            throw new IOException(ex.Message + "\nЖурнал установки: " + log + "\nПапка резервной копии: " + backup, ex);
        } finally {
            try { File.Delete(setup); } catch (IOException) { }
            try { File.Delete(setup + ".msi"); } catch (IOException) { }
        }
        // Удаляем только созданные нами временные файлы после успешного запуска.
        try {
            foreach (var path in Directory.GetFiles(backup)) File.Delete(path);
            Directory.Delete(backup);
            File.Delete(log);
        } catch (IOException) { }
    }
}
