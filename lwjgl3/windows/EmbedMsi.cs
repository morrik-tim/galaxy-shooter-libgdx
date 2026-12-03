using System;
using System.ComponentModel;
using System.IO;
using System.Runtime.InteropServices;

// Добавляет готовый MSI в PE-ресурс, который умеют читать уже выпущенные автообновляторы.
public static class EmbedMsi {
    [DllImport("kernel32", CharSet=CharSet.Unicode, SetLastError=true)]
    private static extern IntPtr BeginUpdateResource(string file, bool deleteExisting);
    [DllImport("kernel32", CharSet=CharSet.Unicode, SetLastError=true)]
    private static extern bool UpdateResource(IntPtr handle, IntPtr type, string name, ushort language, byte[] data, uint length);
    [DllImport("kernel32", CharSet=CharSet.Unicode, SetLastError=true)]
    private static extern bool EndUpdateResource(IntPtr handle, bool discard);
    public static void Add(string exe, string msi) {
        byte[] bytes = File.ReadAllBytes(msi);
        IntPtr handle = BeginUpdateResource(exe, false);
        if (handle == IntPtr.Zero) throw new Win32Exception();
        if (!UpdateResource(handle, new IntPtr(10), "MSI", 0, bytes, (uint)bytes.Length)) {
            var error = new Win32Exception();
            EndUpdateResource(handle, true);
            throw error;
        }
        if (!EndUpdateResource(handle, false)) throw new Win32Exception();
    }
}
