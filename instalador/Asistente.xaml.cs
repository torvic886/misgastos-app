using System.ComponentModel;
using System.IO;
using System.Reflection;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using Microsoft.Win32;

namespace MisGastos.Instalador;

public partial class Asistente : Window
{
    private enum Pantalla { Bienvenida, Configuracion, Instalacion, Finalizacion }

    private static readonly Brush Indigo = new SolidColorBrush(Color.FromRgb(55, 48, 163));
    private static readonly Brush Gris = new SolidColorBrush(Color.FromRgb(83, 103, 131));
    private static readonly Brush Pendiente = new SolidColorBrush(Color.FromRgb(155, 166, 183));
    private static readonly string[] NombresEtapas = ["Bienvenida", "Configuración", "Instalación", "Finalización"];
    private readonly MotorMsi motor = new();
    private Pantalla pantalla;
    private CancellationTokenSource? cancelacion;
    private bool instalacionExitosa;
    private int ultimoAvance = -2;

    public Asistente()
    {
        InitializeComponent();
        var icono = BitmapFrame.Create(new Uri("pack://application:,,,/app-icon.ico"));
        Icon = icono;
        Logotipo.Source = icono;
        var version = Assembly.GetExecutingAssembly().GetName().Version!;
        VersionProducto.Text = $"VERSIÓN {version.ToString(3)}";
        Copyright.Text = $"© {DateTime.Today.Year} MisGastos";
        Funciones.ItemsSource = new[]
        {
            new Funcion("\uE9D9", "Control de gastos y presupuestos"),
            new Funcion("\uE716", "Gestión de empleados y turnos"),
            new Funcion("\uE8A5", "Nómina y reportes financieros")
        };
        Continuar.Click += async (_, _) => await Avanzar();
        Atras.Click += (_, _) => Mostrar(Pantalla.Bienvenida);
        Cancelar.Click += (_, _) => Close();
        Examinar.Click += (_, _) => ElegirCarpeta();
        SourceInitialized += (_, _) => AjustarAreaVisible();
        Mostrar(Pantalla.Bienvenida);
    }

    private void AjustarAreaVisible()
    {
        Rect area = SystemParameters.WorkArea;
        double anchoDisponible = Math.Max(320, area.Width - 24);
        double altoDisponible = Math.Max(320, area.Height - 24);
        MinWidth = Math.Min(MinWidth, anchoDisponible);
        MinHeight = Math.Min(MinHeight, altoDisponible);
        Width = Math.Min(Width, anchoDisponible);
        Height = Math.Min(Height, altoDisponible);
        Left = area.Left + (area.Width - Width) / 2;
        Top = area.Top + (area.Height - Height) / 2;
    }

    private void Mostrar(Pantalla destino)
    {
        pantalla = destino;
        FrameworkElement[] vistas = [Bienvenida, Configuracion, Instalacion, Finalizacion];
        for (int i = 0; i < vistas.Length; i++)
            vistas[i].Visibility = i == (int)pantalla ? Visibility.Visible : Visibility.Collapsed;

        Etapas.ItemsSource = NombresEtapas.Select((nombre, indice) =>
        {
            bool actual = indice == (int)pantalla;
            bool lista = indice < (int)pantalla &&
                         (indice != (int)Pantalla.Instalacion || instalacionExitosa);
            string estado = actual ? "etapa actual" : lista ? "completada" : "pendiente";
            return new Etapa(nombre, $"{nombre}, {estado}",
                actual || lista ? "\uE73E" : "\uEA3B", actual || lista ? Indigo : Pendiente,
                actual ? Indigo : Gris);
        }).ToArray();

        Atras.Visibility = pantalla == Pantalla.Configuracion ? Visibility.Visible : Visibility.Collapsed;
        Cancelar.Visibility = pantalla == Pantalla.Finalizacion ? Visibility.Collapsed : Visibility.Visible;
        Continuar.Visibility = pantalla == Pantalla.Instalacion ? Visibility.Collapsed : Visibility.Visible;
        Continuar.Content = pantalla switch
        {
            Pantalla.Configuracion => "_Instalar",
            Pantalla.Finalizacion => "_Cerrar",
            _ => "_Siguiente →"
        };
        if (pantalla != Pantalla.Instalacion) Continuar.Focus();
    }

    private async Task Avanzar()
    {
        switch (pantalla)
        {
            case Pantalla.Bienvenida:
                try
                {
                    Ruta.Text = MotorMsi.UbicacionInstalada() ?? Path.Combine(
                        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "MisGastos");
                    Mostrar(Pantalla.Configuracion);
                }
                catch (Win32Exception ex)
                {
                    PresentarError($"Windows Installer no pudo comprobar instalaciones anteriores (código {ex.NativeErrorCode}).");
                }
                break;
            case Pantalla.Configuracion:
                if (ValidarRuta() is { } ruta) await Instalar(ruta);
                break;
            case Pantalla.Finalizacion:
                Close();
                break;
        }
    }

    private void ElegirCarpeta()
    {
        var dialogo = new OpenFolderDialog
        {
            Title = "Selecciona la carpeta de instalación",
            InitialDirectory = Directory.Exists(Ruta.Text) ? Ruta.Text :
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData)
        };
        if (dialogo.ShowDialog(this) == true)
        {
            Ruta.Text = dialogo.FolderName;
            AvisoRuta.Text = "";
        }
    }

    private string? ValidarRuta()
    {
        string entrada = Ruta.Text.Trim();
        try
        {
            if (entrada.Length < 3 || !char.IsAsciiLetter(entrada[0]) || entrada[1] != ':' ||
                entrada[2] != '\\' || entrada.IndexOfAny(['"', '*', '?', '<', '>', '|']) >= 0 ||
                entrada.Any(char.IsControl))
                throw new ArgumentException();

            string ruta = Path.TrimEndingDirectorySeparator(Path.GetFullPath(entrada));
            if (ruta.Length <= 3 || File.Exists(ruta)) throw new ArgumentException();
            var items = Directory.Exists(ruta) ? Directory.EnumerateFileSystemEntries(ruta) : Enumerable.Empty<string>();
            if (items.Any() && MessageBox.Show(this,
                "La carpeta seleccionada contiene archivos. ¿Deseas continuar con esta ubicación?",
                "MisGastos — Carpeta existente", MessageBoxButton.YesNo, MessageBoxImage.Warning,
                MessageBoxResult.No) != MessageBoxResult.Yes)
                return null;
            AvisoRuta.Text = "";
            return ruta;
        }
        catch (Exception ex) when (ex is ArgumentException or IOException or UnauthorizedAccessException or NotSupportedException)
        {
            AvisoRuta.Text = "Elige una carpeta local válida y accesible.";
            Ruta.Focus();
            return null;
        }
    }

    private async Task Instalar(string ruta)
    {
        using var solicitud = new CancellationTokenSource();
        cancelacion = solicitud;
        Mostrar(Pantalla.Instalacion);
        Progreso.IsIndeterminate = true;
        var avance = new Progress<int?>(valor =>
        {
            if (pantalla != Pantalla.Instalacion || solicitud.IsCancellationRequested) return;
            Progreso.IsIndeterminate = !valor.HasValue;
            Progreso.Value = valor ?? 0;
            EstadoInstalacion.Text = valor.HasValue
                ? $"Instalando archivos… {valor} %" : "Preparando la instalación…";
        });

        MotorMsi.Resultado resultado;
        try
        {
            IntPtr ventana = new WindowInteropHelper(this).Handle;
            resultado = await Task.Run(() => motor.Instalar(ruta, ventana, solicitud.Token, valor =>
            {
                int actual = valor ?? -1;
                if (Interlocked.Exchange(ref ultimoAvance, actual) != actual)
                    ((IProgress<int?>)avance).Report(valor);
            }, () => Dispatcher.Invoke(ConfirmarArchivosEnUso)));
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or Win32Exception)
        {
            PresentarError(ex is UnauthorizedAccessException
                ? "Windows impidió el acceso a una carpeta requerida para la instalación."
                : "Ocurrió un error al preparar o ejecutar el paquete de instalación.");
            return;
        }
        finally
        {
            cancelacion = null;
        }

        Environment.ExitCode = (int)resultado.Codigo;
        instalacionExitosa = resultado.Codigo is 0 or 3010 or 1641;
        TituloResultado.Text = resultado.Codigo switch
        {
            0 or 3010 or 1641 => "Instalación completada",
            1602 => "Instalación cancelada",
            _ => "No se pudo completar la instalación"
        };
        DetalleResultado.Text = resultado.Codigo switch
        {
            0 => "MisGastos está listo para usar. Puedes abrirlo desde el menú Inicio.",
            3010 or 1641 => "Windows requiere un reinicio para terminar la instalación. Guarda tu trabajo y reinicia el equipo.",
            1602 => "Windows Installer confirmó la cancelación.",
            1618 => "Hay otra instalación en curso. Espera a que termine e inténtalo de nuevo.",
            1638 => "Ya está instalada otra versión de MisGastos. Comprueba la versión desde Configuración de Windows.",
            1925 or 740 or 5 => "Windows denegó el acceso. Verifica los permisos de la carpeta seleccionada e inténtalo de nuevo.",
            _ => $"Windows Installer devolvió el código {resultado.Codigo}."
        };
        if (!instalacionExitosa && resultado.Registro is { } registro && File.Exists(registro))
            DetalleResultado.Text += $"\n\nRegistro en este equipo\n{registro}";
        Mostrar(Pantalla.Finalizacion);
    }

    private bool ConfirmarArchivosEnUso() => MessageBox.Show(this,
        "Hay archivos en uso. Cierra MisGastos y las aplicaciones que usen su carpeta, y pulsa Reintentar.",
        "MisGastos — Archivos en uso", MessageBoxButton.OKCancel, MessageBoxImage.Warning) == MessageBoxResult.OK;

    private void PresentarError(string mensaje)
    {
        Environment.ExitCode = 1;
        TituloResultado.Text = "No se pudo completar la instalación";
        DetalleResultado.Text = mensaje;
        Mostrar(Pantalla.Finalizacion);
    }

    protected override void OnClosing(CancelEventArgs e)
    {
        if (cancelacion is { } solicitud)
        {
            e.Cancel = true;
            if (!solicitud.IsCancellationRequested && MessageBox.Show(this,
                "¿Deseas cancelar la instalación?", "MisGastos — Instalación",
                MessageBoxButton.YesNo, MessageBoxImage.Question, MessageBoxResult.No) == MessageBoxResult.Yes)
            {
                solicitud.Cancel();
                Cancelar.IsEnabled = false;
                Progreso.IsIndeterminate = true;
                EstadoInstalacion.Text = "Cancelando. Espera a que Windows Installer termine…";
            }
        }
        base.OnClosing(e);
    }

    private record Funcion(string Icono, string Nombre);
    private record Etapa(string Nombre, string Descripcion, string Icono, Brush ColorIcono, Brush ColorTexto);
}
