using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Reflection;
using System.Runtime.InteropServices;

internal static class CoppermineLauncher
{
    [DllImport("kernel32.dll")] private static extern bool SetConsoleIcon(IntPtr icon);

    private static int Main(string[] args)
    {
#if CLIENT
        const string side = "client";
        const string label = "Coppermine Client";
#else
        const string side = "server";
        const string label = "Coppermine Server";
#endif
        string executable = Assembly.GetExecutingAssembly().Location;
        string home = Directory.GetParent(Path.GetDirectoryName(executable)).FullName;
        Console.Title = label;
        using (Icon icon = Icon.ExtractAssociatedIcon(executable))
        {
            if (icon != null) SetConsoleIcon(icon.Handle);
            if (args.Length == 1 && args[0] == "--check")
            {
                Console.WriteLine(label + " -> " + home);
                return 0;
            }
            int result;
            try
            {
                var start = new ProcessStartInfo("py.exe",
                    "-3 \"" + Path.Combine(home, "tools", "coppermine.py") + "\" " + side +
                    (Array.IndexOf(args, "--installed") >= 0 ? " --installed" : "") +
                    (Array.IndexOf(args, "--join") >= 0 ? " --join" : ""));
                start.WorkingDirectory = home;
                start.UseShellExecute = false;
                using (Process process = Process.Start(start))
                {
                    process.WaitForExit();
                    result = process.ExitCode;
                }
            }
            catch (Exception error)
            {
                Console.Error.WriteLine(error.Message);
                result = 1;
            }
            if (result != 0 && !Console.IsInputRedirected)
            {
                Console.WriteLine("Press any key to close...");
                Console.ReadKey(true);
            }
            return result;
        }
    }
}
