package paralela.benchmark;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import paralela.contagem.DispositivoOpenCL;

/** Descrição do ambiente de execução (SO, JVM, CPU, dispositivos OpenCL). */
public final class Ambiente {

    private Ambiente() {
    }

    public static List<String> descrever(List<DispositivoOpenCL> dispositivos) {
        Runtime rt = Runtime.getRuntime();
        List<String> l = new ArrayList<>();
        l.add("Data: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        l.add("Sistema operacional: " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")");
        l.add("Java: " + System.getProperty("java.vm.name") + " " + System.getProperty("java.runtime.version")
                + " (" + System.getProperty("java.vendor") + ")");
        l.add("CPU: " + nomeCpu());
        l.add("Processadores lógicos visíveis para a JVM: " + rt.availableProcessors());
        l.add("Heap máximo da JVM: " + rt.maxMemory() / (1024 * 1024) + " MB");
        l.add("Dispositivos OpenCL:");
        if (dispositivos.isEmpty()) {
            l.add("  (nenhum)");
        }
        for (DispositivoOpenCL d : dispositivos) {
            l.add("  " + d);
        }
        return l;
    }

    public static void gravar(Path arquivo, List<String> linhas) throws IOException {
        Files.createDirectories(arquivo.toAbsolutePath().getParent());
        Files.write(arquivo, linhas, StandardCharsets.UTF_8);
    }

    /** Nome comercial do processador (registro do Windows ou /proc/cpuinfo); senão o identificador. */
    public static String nomeCpu() {
        String os = System.getProperty("os.name", "").toLowerCase();
        try {
            if (os.contains("win")) {
                Process p = new ProcessBuilder("reg", "query",
                        "HKLM\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0", "/v", "ProcessorNameString")
                        .redirectErrorStream(true).start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String linha;
                    while ((linha = r.readLine()) != null) {
                        int i = linha.indexOf("REG_SZ");
                        if (i >= 0) {
                            return linha.substring(i + "REG_SZ".length()).strip();
                        }
                    }
                }
            } else {
                Path cpuinfo = Path.of("/proc/cpuinfo");
                if (Files.exists(cpuinfo)) {
                    for (String linha : Files.readAllLines(cpuinfo)) {
                        if (linha.startsWith("model name")) {
                            return linha.substring(linha.indexOf(':') + 1).strip();
                        }
                    }
                }
            }
        } catch (IOException e) {
            // cai no identificador genérico
        }
        String id = System.getenv("PROCESSOR_IDENTIFIER");
        return id != null ? id : System.getProperty("os.arch");
    }
}
