package com.brsvs.jarstarter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Read-only Windows process snapshot; never attaches to or modifies a JVM. */
final class JvmProcesses {
    record Info(long pid, long parentPid, String name, String executable, String command,
                Instant started, long workingSetBytes, double cpuSeconds) { }

    static List<Info> snapshot() throws Exception {
        if (!System.getProperty("os.name").startsWith("Windows"))
            throw new IOException("Bu panel Windows süreç bilgilerini kullanır.");
        String script = """
            $ErrorActionPreference = 'Stop'
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            function Encode([string]$value) { [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($value)) }
            Get-CimInstance Win32_Process -Filter "Name = 'java.exe' OR Name = 'javaw.exe'" | ForEach-Object {
                $start = ''
                if ($_.CreationDate) { $start = $_.CreationDate.ToUniversalTime().ToString('o') }
                $memory = '-1'; if ($null -ne $_.WorkingSetSize) { $memory = [string]$_.WorkingSetSize }
                $cpu = '-1'; if ($null -ne $_.KernelModeTime -and $null -ne $_.UserModeTime) { $cpu = [string]([decimal]$_.KernelModeTime + [decimal]$_.UserModeTime) }
                @([string]$_.ProcessId, [string]$_.ParentProcessId, (Encode $_.Name), (Encode $_.ExecutablePath), (Encode $_.CommandLine), $start, $memory, $cpu) -join "`t"
            }
            """;
        String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        Path output = Files.createTempFile("jarspace-processes-", ".txt");
        Path errors = Files.createTempFile("jarspace-process-errors-", ".txt");
        Process process = null;
        try {
            String systemRoot = System.getenv("SystemRoot");
            if (systemRoot == null) throw new IOException("Windows PowerShell yolu bulunamadı.");
            Path powershell = Path.of(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
            process = new ProcessBuilder(powershell.toString(), "-NoLogo", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded)
                    .redirectOutput(output.toFile()).redirectError(errors.toFile()).start();
            if (!process.waitFor(12, TimeUnit.SECONDS)) throw new IOException("Süreç sorgusu zaman aşımına uğradı. Yenilemeyi deneyin.");
            if (process.exitValue() != 0) throw new IOException("Windows süreç bilgileri okunamadı. CIM / PowerShell erişimini kontrol edin.");
            var result = new ArrayList<Info>();
            for (String line : Files.readAllLines(output, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) result.add(parse(line.replace("\uFEFF", "")));
            }
            result.sort(Comparator.comparingLong(Info::pid));
            return List.copyOf(result);
        } finally {
            if (process != null && process.isAlive()) { process.destroyForcibly(); process.waitFor(3, TimeUnit.SECONDS); }
            Files.deleteIfExists(output); Files.deleteIfExists(errors);
        }
    }

    static Info parse(String row) throws IOException {
        try {
            String[] fields = row.split("\t", -1);
            if (fields.length != 8) throw new IllegalArgumentException();
            return new Info(Long.parseLong(fields[0]), Long.parseLong(fields[1]), decode(fields[2]), decode(fields[3]), decode(fields[4]),
                    fields[5].isBlank() ? null : OffsetDateTime.parse(fields[5]).toInstant(), Long.parseLong(fields[6]), Double.parseDouble(fields[7]) / 10_000_000.0);
        } catch (RuntimeException e) { throw new IOException("Windows süreç yanıtı çözümlenemedi.", e); }
    }
    private static String decode(String value) { return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8); }
}
