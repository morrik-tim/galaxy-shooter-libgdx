using System;
using System.ComponentModel;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Windows.Forms;

internal static class Uninstall {
    // У всех выпусков игры один UpgradeCode, но каждый пакет имеет свой ProductCode.
    private const string UpgradeCode = "{08E87823-9E2E-48E1-AF53-6A2F9231C2A1}";
    [DllImport("msi.dll", CharSet = CharSet.Unicode)]
    private static extern uint MsiEnumRelatedProducts(string upgrade, uint reserved, uint index, StringBuilder product);
    [DllImport("msi.dll", CharSet = CharSet.Unicode)]
    private static extern uint MsiGetProductInfo(string product, string property, StringBuilder value, ref uint length);

    [STAThread]
    private static void Main() {
        try {
            string here = AppDomain.CurrentDomain.BaseDirectory.TrimEnd(Path.DirectorySeparatorChar);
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
                Process.Start(new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, "msiexec.exe"),
                    "/x " + product) { UseShellExecute = false, WorkingDirectory = Environment.SystemDirectory });
                return;
            }
            throw new InvalidOperationException("Windows не нашла установленную копию Galaxy Shooter в этой папке.");
        } catch (Exception ex) {
            MessageBox.Show(ex.Message, "Удаление Galaxy Shooter", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }
}
