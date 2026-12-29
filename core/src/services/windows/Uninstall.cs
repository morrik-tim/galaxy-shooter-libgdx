using System;
using System.ComponentModel;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Windows;

internal static class Uninstall {
    // У всех выпусков игры один UpgradeCode, но каждый пакет имеет свой ProductCode.
    private const string UpgradeCode = "{08E87823-9E2E-48E1-AF53-6A2F9231C2A1}";
    [DllImport("msi.dll", CharSet = CharSet.Unicode)]
    private static extern uint MsiEnumRelatedProducts(string upgrade, uint reserved, uint index, StringBuilder product);
    [DllImport("msi.dll", CharSet = CharSet.Unicode)]
    private static extern uint MsiGetProductInfo(string product, string property, StringBuilder value, ref uint length);

    [STAThread]
    private static void Main(string[] args) {
        new Application { ShutdownMode = ShutdownMode.OnExplicitShutdown };
        try {
            string here = AppDomain.CurrentDomain.BaseDirectory.TrimEnd(Path.DirectorySeparatorChar);
            if (args.Length == 0) {
                string temp = Path.Combine(Path.GetTempPath(), "GalaxyShooter-remove-" + Guid.NewGuid() + ".exe");
                File.Copy(typeof(Uninstall).Assembly.Location, temp);
                Process.Start(new ProcessStartInfo(temp, "\"" + here + "\"") { WorkingDirectory = Path.GetTempPath() });
                return;
            }
            if (args.Length != 1) return;
            here = Path.GetFullPath(args[0]);
            for (uint index = 0; ; index++) {
                var product = new StringBuilder(39);
                uint result = MsiEnumRelatedProducts(UpgradeCode, 0, index, product);
                if (result == 259) break; // Список зарегистрированных версий закончился.
                if (result != 0) throw new Win32Exception((int)result);
                var folder = new StringBuilder(32768);
                uint capacity = (uint)folder.Capacity;
                if (MsiGetProductInfo(product.ToString(), "InstallLocation", folder, ref capacity) != 0) continue;
                if (!String.Equals(here, folder.ToString().TrimEnd(Path.DirectorySeparatorChar),
                                   StringComparison.OrdinalIgnoreCase)) continue;
                var confirm = new GameWindow("Удаление игры", "Удалить Galaxy Shooter из папки " + here + "?");
                bool remove = false;
                confirm.Button("Primary", "Отмена", confirm.window.Close);
                confirm.Button("Secondary", "Удалить", delegate { remove = true; confirm.window.Close(); });
                confirm.window.ShowDialog();
                if (remove) {
                    var ui = new GameWindow("Удаление игры", "Windows удаляет файлы Galaxy Shooter.");
                    ui.RunWork(delegate {
                        using (var process = Process.Start(new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, "msiexec.exe"),
                            "/x " + product + " /quiet /norestart") { UseShellExecute = false })) {
                            process.WaitForExit();
                            if (process.ExitCode != 0 && process.ExitCode != 3010) throw new Win32Exception(process.ExitCode);
                        }
                    }, "Galaxy Shooter удалена.");
                }
                return;
            }
            throw new InvalidOperationException("Windows не нашла установленную копию Galaxy Shooter в этой папке.");
        } catch (Exception ex) {
            var ui = new GameWindow("Ошибка удаления", ex.Message);
            ui.Button("Primary", "Закрыть", ui.window.Close);
            ui.window.ShowDialog();
        }
    }
}
