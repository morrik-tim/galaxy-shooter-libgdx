using System;
using System.ComponentModel;
using System.IO;
using System.Runtime.InteropServices;

internal static class MsiPayload {
    [DllImport("kernel32", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr LoadLibraryEx(string path, IntPtr reserved, uint flags);
    [DllImport("kernel32", CharSet = CharSet.Unicode)]
    private static extern IntPtr FindResource(IntPtr module, string name, IntPtr type);
    [DllImport("kernel32")] private static extern uint SizeofResource(IntPtr module, IntPtr resource);
    [DllImport("kernel32")] private static extern IntPtr LoadResource(IntPtr module, IntPtr resource);
    [DllImport("kernel32")] private static extern IntPtr LockResource(IntPtr resource);
    [DllImport("kernel32")] private static extern bool FreeLibrary(IntPtr module);

    // В проверенном EXE jpackage хранит пакет Windows Installer как ресурс RCDATA с именем MSI.
    internal static void ExtractMsi(string setup, string target) {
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
