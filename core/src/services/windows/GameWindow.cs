using System;
using System.Reflection;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Markup;
using System.Windows.Media;
using System.Windows.Media.Imaging;

internal sealed class GameWindow {
    private static readonly Assembly Assembly = typeof(GameWindow).Assembly;
#if LAB
    internal static readonly bool Preview = true;
#else
    internal static readonly bool Preview = false;
#endif
    public readonly Window window;
    public T Find<T>(string name) where T : FrameworkElement { return (T)window.FindName(name); }
    public GameWindow() {
        using (var stream = Assembly.GetManifestResourceStream("setup.xaml"))
            window = (Window)XamlReader.Load(stream);
        Find<Image>("Ship").Source = Picture("ship.png", 384);
        Find<Image>("Stars").Source = Picture("stars.gif", 900);
        Find<TextBlock>("Brand").FontFamily = new FontFamily(new Uri("pack://application:,,,/"),
            "/" + Assembly.GetName().Name + ";component/fonts/#Rajdhani");
        Find<TextBlock>("Brand").FontWeight = FontWeights.Bold;
        Find<TextBlock>("BuildLabel").Text = "WINDOWS x64    /    " + Assembly.GetName().Version.ToString(3) + (Preview ? "    /    LAB" : "");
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


    public GameWindow(string title, string description) : this() {
        window.Title = title + " — Galaxy Shooter";
        Find<TextBlock>("Heading").Text = title;
        Find<TextBlock>("Description").Text = description;
        Find<FrameworkElement>("Destination").Visibility = Visibility.Collapsed;
        Find<Button>("Primary").Visibility = Visibility.Collapsed;
        Find<Button>("Secondary").Visibility = Visibility.Collapsed;
    }

    public void Button(string name, string text, Action click) {
        var button = Find<Button>(name);
        button.Content = text;
        button.Visibility = Visibility.Visible;
        button.Click += delegate { click(); };
    }

    public void RunWork(Action work, string success) {
        var bar = Find<ProgressBar>("Progress");
        bar.Visibility = Visibility.Visible;
        bar.IsIndeterminate = true;
        bool busy = true;
        window.Closing += delegate(object sender, System.ComponentModel.CancelEventArgs e) { e.Cancel = busy; };
        window.ContentRendered += async delegate {
            try {
                await System.Threading.Tasks.Task.Run(work);
                busy = false;
                if (success == null) { window.Close(); return; }
                Find<TextBlock>("Description").Text = success;
            } catch (Exception ex) {
                var problem = Find<TextBlock>("Problem");
                problem.Visibility = Visibility.Visible;
                problem.Text = ex.Message;
            }
            busy = false;
            bar.Visibility = Visibility.Collapsed;
            Button("Primary", "Закрыть", window.Close);
        };
        window.ShowDialog();
    }
}
