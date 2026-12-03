using System;
using System.ComponentModel;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Reflection;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Markup;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using Microsoft.Win32;
using Forms = System.Windows.Forms;

internal sealed class Setup {
    private static readonly Assembly Assembly = typeof(Setup).Assembly;
    private static readonly string Version = Assembly.GetName().Version.ToString(3);
    private readonly Window window;
    private readonly TextBox folder;
    private readonly Button primary;
    private bool installing, complete;
    private string destination;

    [STAThread]
    private static int Main(string[] args) {
        try {
            // Старые сценарии установки по-прежнему могут передать ключи Windows Installer.
            if (args.Length != 0) return RunMsi(args);
            var app = new Application();
            return app.Run(new Setup(FindGame()).window);
        } catch (Exception ex) {
            if (args.Length == 0) MessageBox.Show(ex.Message, "Установка Galaxy Shooter");
            return 1603;
        }
    }

    private T Find<T>(string name) where T : FrameworkElement { return (T)window.FindName(name); }

    private readonly string existing;

    private Setup(string existing) {
        this.existing = existing;
        using (var stream = Assembly.GetManifestResourceStream("setup.xaml"))
            window = (Window)XamlReader.Load(stream);
        Find<Image>("Ship").Source = Picture("ship.png", 384);
        Find<Image>("Stars").Source = Picture("stars.gif", 900);
        Find<TextBlock>("Brand").FontFamily = new FontFamily(new Uri("pack://application:,,,/"),
            "/" + Assembly.GetName().Name + ";component/fonts/#Rajdhani");
        Find<TextBlock>("Brand").FontWeight = FontWeights.Bold;
        Find<TextBlock>("BuildLabel").Text = "WINDOWS x64    /    " + Version;
        primary = Find<Button>("Primary");
        folder = Find<TextBox>("Folder");
        folder.Text = existing ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Galaxy Shooter");
        folder.IsReadOnly = existing != null;
        var browse = Find<Button>("Browse");
        browse.Visibility = existing == null ? Visibility.Visible : Visibility.Collapsed;
        browse.Click += delegate {
            using (var picker = new Forms.FolderBrowserDialog { Description = "Выберите папку для Galaxy Shooter", SelectedPath = folder.Text }) {
                if (picker.ShowDialog() == Forms.DialogResult.OK) folder.Text = picker.SelectedPath;
            }
        };
        bool same = existing != null && FileVersionInfo.GetVersionInfo(Path.Combine(existing, "Galaxy Shooter.exe")).ProductVersion == Version;
        Find<TextBlock>("Heading").Text = existing == null ? "Установка игры" : same ? "Игра уже установлена" : "Обновление игры";
        Find<TextBlock>("Description").Text = existing == null ? "Выберите папку для игры. Java уже входит в комплект." :
            same ? "Можно запустить игру или закрыть это окно." : "Новая версия будет установлена в текущую папку игры.";
        complete = same;
        destination = folder.Text;
        primary.Content = same ? "Запустить игру" : existing == null ? "Установить" : "Обновить";
        primary.Click += async delegate { await Activate(); };
        Find<Button>("Secondary").Click += delegate { window.Close(); };
        window.Closing += delegate(object sender, CancelEventArgs e) { e.Cancel = installing; };
    }

    private static BitmapImage Picture(string name, int width) {
        using (var stream = Assembly.GetManifestResourceStream(name)) {
            var image = new BitmapImage();
            image.BeginInit();
            image.CacheOption = BitmapCacheOption.OnLoad;
            image.DecodePixelWidth = width;
            image.StreamSource = stream;
            image.EndInit();
            image.Freeze();
            return image;
        }
    }

    private static string FindGame() {
        foreach (var hive in new[] { Registry.CurrentUser, Registry.LocalMachine }) {
            using (var products = hive.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Uninstall")) {
                if (products == null) continue;
                foreach (string key in products.GetSubKeyNames()) {
                    using (var p = products.OpenSubKey(key)) {
                        if (p == null || !Equals(p.GetValue("DisplayName"), "Galaxy Shooter") || !Equals(p.GetValue("Publisher"), "MRT Games")) continue;
                        var path = p.GetValue("InstallLocation") as string;
                        if (!String.IsNullOrEmpty(path) && File.Exists(Path.Combine(path, "Galaxy Shooter.exe"))) return path.TrimEnd('\\');
                    }
                }
            }
        }
        return null;
    }

    private async Task Activate() {
        if (installing) return;
        var problem = Find<TextBlock>("Problem");
        problem.Visibility = Visibility.Collapsed;
        try {
            if (complete) {
                Process.Start(new ProcessStartInfo(Path.Combine(destination, "Galaxy Shooter.exe")) { WorkingDirectory = destination, UseShellExecute = false });
                window.Close();
                return;
            }
            string input = folder.Text.Trim();
            if (input.Length < 3 || input[1] != ':' || input[2] != '\\' || input.IndexOf('"') >= 0)
                throw new IOException("Введите полный путь к папке на локальном диске.");
            destination = Path.GetFullPath(input).TrimEnd('\\');
            if (destination.Length <= 2 || File.Exists(destination) || (existing == null && Directory.Exists(destination) && Directory.EnumerateFileSystemEntries(destination).Any()))
                throw new IOException("Выберите отдельную пустую папку для игры.");
            if (Process.GetProcessesByName("Galaxy Shooter").Length != 0)
                throw new IOException("Закройте игру и повторите установку.");

            installing = true;
            SetBusy(true);
            string log = Path.Combine(Path.GetTempPath(), "GalaxyShooter-" + Guid.NewGuid() + ".log");
            int code = await Task.Run(() => RunMsi(new[] { "/quiet", "/norestart", "INSTALLDIR=" + destination, "/L*v", log }));
            if (code != 0 && code != 3010)
                throw new IOException((code == 1638 ? "Уже установлена другая версия игры." : "Windows не завершила установку (код " + code + ").") + (File.Exists(log) ? "\nЖурнал: " + log : ""));
            if (code == 3010) {
                Find<TextBlock>("Heading").Text = "Требуется перезагрузка";
                Find<TextBlock>("Description").Text = "Перезагрузите Windows для завершения установки.";
                primary.Visibility = Visibility.Collapsed;
            } else {
                if (!File.Exists(Path.Combine(destination, "Galaxy Shooter.exe"))) throw new IOException("Не удалось найти игру после установки. Журнал: " + log);
                complete = true;
                Find<TextBlock>("Heading").Text = "Всё готово";
                Find<TextBlock>("Description").Text = "Galaxy Shooter " + Version + " установлена. Можно начинать игру.";
                primary.Content = "Запустить игру";
            }
            Find<StackPanel>("Destination").Visibility = Visibility.Collapsed;
        } catch (Exception ex) {
            problem.Text = ex.Message;
            problem.Visibility = Visibility.Visible;
        } finally {
            installing = false;
            SetBusy(false);
        }
    }

    private void SetBusy(bool busy) {
        var progress = Find<ProgressBar>("Progress");
        progress.IsIndeterminate = busy;
        progress.Visibility = busy ? Visibility.Visible : Visibility.Collapsed;
        primary.IsEnabled = Find<Button>("Secondary").IsEnabled = Find<StackPanel>("Destination").IsEnabled = !busy;
        if (busy) primary.Content = "Установка…";
        else if (!complete) primary.Content = existing == null ? "Установить" : "Обновить";
    }

    private static int RunMsi(string[] args) {
        string work = Path.Combine(Path.GetTempPath(), "GalaxyShooter-" + Guid.NewGuid());
        Directory.CreateDirectory(work);
        string msi = Path.Combine(work, "Galaxy Shooter.msi");
        try {
            MsiPayload.ExtractMsi(Assembly.Location, msi);
            // У MSI свой синтаксис: кавычки ставятся вокруг значения свойства после '='.
            string command = "/i \"" + msi + "\"";
            foreach (string arg in args) {
                if (arg.IndexOf('"') >= 0) throw new ArgumentException("Недопустимые кавычки в параметре.");
                int equals = arg.IndexOf('=');
                // msiexec распознаёт ключи /quiet и /L*v только без внешних кавычек.
                if ((arg.StartsWith("/") || arg.StartsWith("-")) && !arg.Any(Char.IsWhiteSpace))
                    command += " " + arg;
                else if (equals > 0 && arg.Substring(0, equals).All(c => Char.IsLetterOrDigit(c) || c == '_'))
                    command += " " + arg.Substring(0, equals + 1) + "\"" + arg.Substring(equals + 1) + "\"";
                else
                    command += " \"" + arg + "\"";
            }
            using (var process = Process.Start(new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, "msiexec.exe"), command) { UseShellExecute = false })) {
                process.WaitForExit();
                return process.ExitCode;
            }
        } finally {
            if (File.Exists(msi)) File.Delete(msi);
            Directory.Delete(work);
        }
    }
}
