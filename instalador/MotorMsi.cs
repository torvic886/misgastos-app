using System.ComponentModel;
using System.IO;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Text;

namespace MisGastos.Instalador;

internal sealed class MotorMsi
{
    private const string UpgradeCode = "{3F2B8C1E-7A4D-4E9B-9C55-1D2A6B7E8F90}";
    private const uint UiExternaConUac = 2 | 0x200;
    private const uint Filtro = (1 << 1) | (1 << 2) | (1 << 5) | (1 << 6) |
                                (1 << 8) | (1 << 9) | (1 << 10) | (1 << 25);
    private const int Aceptar = 1;
    private const int Cancelar = 2;
    private const int Reintentar = 4;

    internal static string? UbicacionInstalada()
    {
        for (uint indice = 0; ; indice++)
        {
            var producto = new StringBuilder(39);
            uint resultado = MsiEnumRelatedProducts(UpgradeCode, 0, indice, producto);
            if (resultado == 259) return null;
            if (resultado != 0) throw new Win32Exception((int)resultado);

            uint longitud = 32768;
            var ruta = new StringBuilder((int)longitud);
            if (MsiGetProductInfo(producto.ToString(), "InstallLocation", ruta, ref longitud) == 0 &&
                Path.IsPathFullyQualified(ruta.ToString()))
            {
                return ruta.ToString();
            }
        }
    }

    internal Resultado Instalar(string ruta, IntPtr ventana, CancellationToken cancelacion,
                               Action<int?> progreso, Func<bool> archivosEnUso)
    {
        var directorio = Directory.CreateTempSubdirectory("MisGastos-");
        string paquete = Path.Combine(directorio.FullName, "MisGastos.msi");
        string registro = Path.Combine(Path.GetTempPath(), $"MisGastos-{Guid.NewGuid():N}.log");
        int total = 0;
        long posicion = 0;
        int direccion = 1;
        int avancePorAccion = 0;

        int Recibir(IntPtr contexto, uint mensaje, uint datos)
        {
            // No propagar excepciones administradas a Windows Installer.
            try
            {
                switch (mensaje & 0xff000000)
                {
                    case 0x05000000: // FilesInUse
                        return !cancelacion.IsCancellationRequested && archivosEnUso() ? Reintentar : Cancelar;
                    case 0x19000000: // Restart Manager: volver a enumerar tras cerrar las aplicaciones.
                        return !cancelacion.IsCancellationRequested && archivosEnUso() ? Reintentar : Cancelar;
                    case 0x08000000: // ActionStart
                        avancePorAccion = 0;
                        return cancelacion.IsCancellationRequested ? Cancelar : Aceptar;
                    case 0x09000000: // ActionData
                        posicion += (long)direccion * avancePorAccion;
                        if (avancePorAccion != 0) InformarAvance();
                        return cancelacion.IsCancellationRequested ? Cancelar : Aceptar;
                    case 0x0a000000: // Progress
                        int cantidad = MsiRecordGetInteger(datos, 2);
                        switch (MsiRecordGetInteger(datos, 1))
                        {
                            case 0:
                                total = Math.Max(0, cantidad);
                                direccion = MsiRecordGetInteger(datos, 3) == 1 ? -1 : 1;
                                posicion = direccion == -1 ? total : 0;
                                avancePorAccion = 0;
                                break;
                            case 1:
                                avancePorAccion = MsiRecordGetInteger(datos, 3) == 1 ? Math.Max(0, cantidad) : 0;
                                break;
                            case 2:
                                posicion += (long)direccion * Math.Max(0, cantidad);
                                break;
                            case 3:
                                total = (int)Math.Min(int.MaxValue, (long)total + Math.Max(0, cantidad));
                                break;
                        }
                        InformarAvance();
                        return cancelacion.IsCancellationRequested ? Cancelar : Aceptar;
                    default:
                        return 0;
                }
            }
            catch (Exception)
            {
                return Cancelar;
            }
        }

        void InformarAvance() => progreso(total > 0 ? (int)Math.Clamp(100L * posicion / total, 0, 99) : null);

        try
        {
            using (Stream recurso = Assembly.GetExecutingAssembly().GetManifestResourceStream("MisGastos.msi")
                ?? throw new InvalidDataException("No se encontró el paquete de instalación."))
            using (var salida = new FileStream(paquete, FileMode.CreateNew, FileAccess.Write, FileShare.None))
            {
                byte[] bloque = new byte[128 * 1024];
                for (int leidos; (leidos = recurso.Read(bloque)) > 0;)
                {
                    cancelacion.ThrowIfCancellationRequested();
                    salida.Write(bloque, 0, leidos);
                }
            }
            cancelacion.ThrowIfCancellationRequested();
            progreso(null);

            IntPtr propietaria = ventana;
            uint nivelAnterior = MsiSetInternalUI(UiExternaConUac, ref propietaria);
            Controlador controlador = Recibir;
            try
            {
                uint estado = MsiSetExternalUIRecord(controlador, Filtro, IntPtr.Zero, IntPtr.Zero);
                if (estado != 0) return new(estado, null);
                MsiEnableLog(0x1fff, registro, 0);
                // El MSI decide el ámbito y las operaciones de actualización y retirada.
                string propiedades = $"INSTALLDIR=\"{Path.TrimEndingDirectorySeparator(ruta)}\" REBOOT=ReallySuppress";
                uint codigo = MsiInstallProduct(paquete, propiedades);
                return new(codigo, codigo is 0 or 1602 or 1641 or 3010 ? null : registro);
            }
            finally
            {
                MsiEnableLog(0, null, 0);
                MsiSetExternalUIRecord(null, 0, IntPtr.Zero, IntPtr.Zero);
                MsiSetInternalUI(nivelAnterior, ref propietaria);
                GC.KeepAlive(controlador);
            }
        }
        catch (OperationCanceledException) when (cancelacion.IsCancellationRequested)
        {
            return new(1602, null);
        }
        finally
        {
            try
            {
                File.Delete(paquete);
                directorio.Delete();
            }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
        }
    }

    internal record Resultado(uint Codigo, string? Registro);

    [UnmanagedFunctionPointer(CallingConvention.Winapi)]
    private delegate int Controlador(IntPtr contexto, uint tipo, uint registro);

    [DllImport("msi.dll", ExactSpelling = true)]
    private static extern uint MsiSetInternalUI(uint nivel, ref IntPtr ventana);

    [DllImport("msi.dll", ExactSpelling = true)]
    private static extern uint MsiSetExternalUIRecord(Controlador? controlador, uint filtro, IntPtr contexto, IntPtr anterior);

    [DllImport("msi.dll", EntryPoint = "MsiInstallProductW", CharSet = CharSet.Unicode, ExactSpelling = true)]
    private static extern uint MsiInstallProduct(string paquete, string propiedades);

    [DllImport("msi.dll", EntryPoint = "MsiEnableLogW", CharSet = CharSet.Unicode, ExactSpelling = true)]
    private static extern uint MsiEnableLog(uint modo, string? ruta, uint atributos);

    [DllImport("msi.dll", ExactSpelling = true)]
    private static extern int MsiRecordGetInteger(uint registro, uint campo);

    [DllImport("msi.dll", EntryPoint = "MsiEnumRelatedProductsW", CharSet = CharSet.Unicode, ExactSpelling = true)]
    private static extern uint MsiEnumRelatedProducts(string upgradeCode, uint reservado, uint indice, StringBuilder producto);

    [DllImport("msi.dll", EntryPoint = "MsiGetProductInfoW", CharSet = CharSet.Unicode, ExactSpelling = true)]
    private static extern uint MsiGetProductInfo(string producto, string propiedad, StringBuilder valor, ref uint longitud);
}
