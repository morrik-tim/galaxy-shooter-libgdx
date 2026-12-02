using System;
using System.ComponentModel;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Threading;
using System.Windows.Forms;

// Этот процесс работает вне папки игры: Windows Installer может заменить и EXE, и Java.
internal static class UpdateInstaller {
    [STAThread]
    private static void Main(string[] args) {
        if (args.Length != 6) return;
        Application.EnableVisualStyles();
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
        using (var window = new Form())
        using (var worker = new BackgroundWorker()) {
            window.Text = "Обновление Galaxy Shooter";
            window.StartPosition = FormStartPosition.CenterScreen;
            window.FormBorderStyle = FormBorderStyle.FixedDialog;
            window.ControlBox = false;
            window.ClientSize = new Size(420, 85);
            var label = new Label { Text = "Установка Galaxy Shooter " + args[2] + "…", AutoSize = true, Left = 18, Top = 14 };
            window.Controls.Add(label);
            window.Controls.Add(new ProgressBar { Style = ProgressBarStyle.Marquee, Left = 18, Top = 44, Width = 384 });
            worker.DoWork += delegate { Install(args); };
            worker.RunWorkerCompleted += delegate(object sender, RunWorkerCompletedEventArgs e) {
                if (e.Error != null) MessageBox.Show(window, e.Error.Message, "Ошибка обновления", MessageBoxButtons.OK, MessageBoxIcon.Error);
                window.Close();
            };
            window.Shown += delegate { worker.RunWorkerAsync(); };
            Application.Run(window);
        }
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
                ExtractMsi(setup, msi);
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

    [DllImport("kernel32", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr LoadLibraryEx(string path, IntPtr reserved, uint flags);
    [DllImport("kernel32", CharSet = CharSet.Unicode)]
    private static extern IntPtr FindResource(IntPtr module, string name, IntPtr type);
    [DllImport("kernel32")] private static extern uint SizeofResource(IntPtr module, IntPtr resource);
    [DllImport("kernel32")] private static extern IntPtr LoadResource(IntPtr module, IntPtr resource);
    [DllImport("kernel32")] private static extern IntPtr LockResource(IntPtr resource);
    [DllImport("kernel32")] private static extern bool FreeLibrary(IntPtr module);

    // В проверенном EXE jpackage хранит пакет Windows Installer как ресурс RCDATA с именем MSI.
    private static void ExtractMsi(string setup, string target) {
        IntPtr module = LoadLibraryEx(setup, IntPtr.Zero, 2); // LOAD_LIBRARY_AS_DATAFILE
        if (module == IntPtr.Zero) throw new Win32Exception();
        try {
            IntPtr resource = FindResource(module, "MSI", new IntPtr(10));
            int size = checked((int)SizeofResource(module, resource));
            IntPtr data = LockResource(LoadResource(module, resource));
            if (data == IntPtr.Zero || size <= 0) throw new IOException("В установщике не найден пакет MSI.");
            using (var output = new FileStream(target, FileMode.CreateNew, FileAccess.Write, FileShare.None)) {
                byte[] buffer = new byte[65536];
                for (int offset = 0; offset < size;) {
                    int count = Math.Min(buffer.Length, size - offset);
                    Marshal.Copy(IntPtr.Add(data, offset), buffer, 0, count);
                    output.Write(buffer, 0, count);
                    offset += count;
                }
            }
        } finally { FreeLibrary(module); }
    }
}
