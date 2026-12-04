package paralela.benchmark;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;

import paralela.contagem.DispositivoOpenCL;
import paralela.contagem.ParallelCPU;
import paralela.contagem.ParallelGPU;
import paralela.contagem.Resultado;
import paralela.contagem.SerialCPU;
import paralela.texto.Texto;

/**
 * Framework de teste: executa todas as combinações (arquivo × palavra × método/configuração),
 * com execuções de aquecimento descartadas e N execuções medidas, e grava:
 * <ul>
 *   <li>{@code execucoes.csv}: uma linha por execução medida (dados brutos);</li>
 *   <li>{@code resumo.csv}: estatísticas por configuração (média, desvio, IC95%, speedup...);</li>
 *   <li>{@code ambiente.txt}: descrição da máquina.</li>
 * </ul>
 */
public final class Benchmark {

    /** Um arquivo de entrada e as palavras buscadas nele. */
    public record Conjunto(String nome, Path arquivo, List<String> palavras) {
    }

    public record Configuracao(int execucoes, int aquecimentos, List<Integer> threads, boolean usarGpu,
                               int localSize, Path pastaResultados) {
    }

    /** Uma execução medida. */
    private record Execucao(String dataHora, Texto texto, String palavra, String metodo, Integer threads,
                            String dispositivo, int execucao, Resultado r, double setupMs) {
    }

    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private Benchmark() {
    }

    /**
     * Conjuntos padrão: os três livros (tamanhos e idiomas diferentes) e, opcionalmente, dois
     * arquivos gerados (≈22 MB e ≈110 MB). Em cada um, uma palavra frequente e uma rara.
     */
    public static List<Conjunto> conjuntosPadrao(Path amostras, boolean incluirGerados) throws IOException {
        List<Conjunto> c = new ArrayList<>();
        c.add(new Conjunto("Dracula", amostras.resolve("Dracula.txt"), List.of("the", "dracula")));
        c.add(new Conjunto("MobyDick", amostras.resolve("MobyDick.txt"), List.of("the", "whale")));
        c.add(new Conjunto("DonQuixote", amostras.resolve("DonQuixote.txt"), List.of("que", "sancho")));
        if (incluirGerados) {
            for (int fator : new int[] {5, 25}) {
                c.add(new Conjunto("Livros-x" + fator, GeradorDeDados.gerar(amostras, fator), List.of("the", "whale")));
            }
        }
        return c;
    }

    public static void executar(Configuracao cfg, List<Conjunto> conjuntos) throws IOException {
        if (cfg.execucoes() < 3) {
            System.out.println("Aviso: o enunciado pede pelo menos 3 execuções por configuração.");
        }
        List<DispositivoOpenCL> dispositivos = new ArrayList<>();
        List<ParallelGPU> gpus = new ArrayList<>();
        if (cfg.usarGpu()) {
            try {
                dispositivos = DispositivoOpenCL.listar();
                for (DispositivoOpenCL d : DispositivoOpenCL.gpus(dispositivos)) {
                    try {
                        ParallelGPU g = new ParallelGPU(d, cfg.localSize());
                        gpus.add(g);
                        System.out.printf(Locale.ROOT, "GPU pronta: %s (setup %.1f ms, local size %d)%n",
                                d.nome(), g.tempoSetupMs(), g.localSize());
                    } catch (RuntimeException e) {
                        System.out.println("Aviso: não foi possível usar " + d.nome() + ": " + e.getMessage());
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                System.out.println("Aviso: OpenCL indisponível, a GPU será ignorada: " + e);
            }
            if (gpus.isEmpty()) {
                System.out.println("Aviso: nenhuma GPU OpenCL utilizável; só CPU será medida.");
            }
        }

        Path pasta = cfg.pastaResultados();
        List<String> ambiente = Ambiente.descrever(dispositivos);
        ambiente.add("Configuração do benchmark: " + cfg.execucoes() + " execuções medidas + "
                + cfg.aquecimentos() + " de aquecimento por configuração; threads " + cfg.threads()
                + "; local size GPU " + cfg.localSize());
        Ambiente.gravar(pasta.resolve("ambiente.txt"), ambiente);
        ambiente.forEach(System.out::println);
        System.out.println();

        List<ParallelCPU> pools = new ArrayList<>();
        for (int t : cfg.threads()) {
            pools.add(new ParallelCPU(t));
        }

        List<Execucao> todas = new ArrayList<>();
        try (Csv csv = new Csv(pasta.resolve("execucoes.csv"),
                "data_hora", "arquivo", "tamanho_bytes", "total_palavras", "palavra", "metodo", "threads",
                "dispositivo", "execucao", "ocorrencias", "tempo_ms", "tempo_kernel_ms",
                "tempo_transferencia_ms", "tempo_setup_ms")) {

            for (Conjunto conjunto : conjuntos) {
                System.gc();
                Texto texto = Texto.carregar(conjunto.arquivo());
                System.out.printf(Locale.ROOT, "== %s: %.2f MB, %,d palavras (carga+normalização %.1f ms)%n",
                        texto.nome(), texto.tamanhoArquivoBytes() / 1e6, texto.totalPalavras(), texto.tempoCargaMs());

                for (String palavra : conjunto.palavras()) {
                    byte[] p = Texto.normalizarPalavra(palavra);
                    long referencia = SerialCPU.contar(texto.dados(), p).ocorrencias();
                    System.out.printf("   palavra \"%s\": %d ocorrências%n", palavra, referencia);

                    Medidor m = new Medidor(cfg, csv, todas, texto, palavra, referencia);
                    m.medir("SerialCPU", 1, "CPU", 0, (t, q) -> SerialCPU.contar(t, q), p);
                    for (ParallelCPU pool : pools) {
                        m.medir("ParallelCPU", pool.threads(), "CPU", 0, pool::contar, p);
                    }
                    for (ParallelGPU g : gpus) {
                        m.medir("ParallelGPU", null, g.dispositivo().nomeCurto(), g.tempoSetupMs(), g::contar, p);
                    }
                }
            }
        } finally {
            pools.forEach(ParallelCPU::close);
            gpus.forEach(ParallelGPU::close);
        }

        gravarResumo(pasta.resolve("resumo.csv"), todas);
        System.out.println();
        System.out.println("Resultados gravados em:");
        System.out.println("  " + pasta.resolve("execucoes.csv"));
        System.out.println("  " + pasta.resolve("resumo.csv"));
        System.out.println("  " + pasta.resolve("ambiente.txt"));
    }

    /** Executa aquecimentos + execuções medidas de uma configuração e grava cada execução. */
    private record Medidor(Configuracao cfg, Csv csv, List<Execucao> todas, Texto texto, String palavra,
                           long referencia) {

        void medir(String metodo, Integer threads, String dispositivo, double setupMs,
                   BiFunction<byte[], byte[], Resultado> contador, byte[] p) throws IOException {
            for (int i = 0; i < cfg.aquecimentos(); i++) {
                contador.apply(texto.dados(), p);
            }
            double soma = 0;
            for (int i = 1; i <= cfg.execucoes(); i++) {
                Resultado r = contador.apply(texto.dados(), p);
                if (r.ocorrencias() != referencia) {
                    throw new IllegalStateException(String.format(
                            "Contagem divergente em %s/%s/%s: %d (esperado %d)",
                            texto.nome(), palavra, rotulo(metodo, threads, dispositivo), r.ocorrencias(), referencia));
                }
                Execucao e = new Execucao(LocalDateTime.now().format(FORMATO_DATA), texto, palavra, metodo, threads,
                        dispositivo, i, r, setupMs);
                todas.add(e);
                csv.linha(e.dataHora(), texto.nome(), texto.tamanhoArquivoBytes(), texto.totalPalavras(), palavra,
                        metodo, threads, dispositivo, i, r.ocorrencias(), r.tempoMs(), r.tempoKernelMs(),
                        r.tempoTransferenciaMs(), metodo.equals("ParallelGPU") ? setupMs : Double.NaN);
                soma += r.tempoMs();
            }
            System.out.printf(Locale.ROOT, "      %-34s média %9.3f ms%n",
                    rotulo(metodo, threads, dispositivo), soma / cfg.execucoes());
        }
    }

    /** Rótulo legível de uma configuração, usado no console, no resumo e nos gráficos. */
    public static String rotulo(String metodo, Integer threads, String dispositivo) {
        return switch (metodo) {
            case "ParallelCPU" -> "ParallelCPU (" + threads + (threads == 1 ? " thread)" : " threads)");
            case "ParallelGPU" -> "ParallelGPU (" + dispositivo + ")";
            default -> metodo;
        };
    }

    private static void gravarResumo(Path arquivo, List<Execucao> execucoes) throws IOException {
        Map<String, List<Execucao>> grupos = new LinkedHashMap<>();
        for (Execucao e : execucoes) {
            String chave = e.texto().nome() + '|' + e.palavra() + '|' + e.metodo() + '|' + e.threads() + '|' + e.dispositivo();
            grupos.computeIfAbsent(chave, k -> new ArrayList<>()).add(e);
        }
        Map<String, Double> mediaSerial = new LinkedHashMap<>();
        for (List<Execucao> g : grupos.values()) {
            Execucao e = g.get(0);
            if (e.metodo().equals("SerialCPU")) {
                mediaSerial.put(e.texto().nome() + '|' + e.palavra(), estatisticas(g).media());
            }
        }

        try (Csv csv = new Csv(arquivo,
                "arquivo", "tamanho_bytes", "tamanho_mb", "total_palavras", "palavra", "ocorrencias", "metodo",
                "threads", "dispositivo", "rotulo", "n", "media_ms", "desvio_ms", "mediana_ms", "min_ms", "max_ms",
                "cv_pct", "ic95_inf_ms", "ic95_sup_ms", "speedup", "eficiencia", "media_kernel_ms",
                "media_transferencia_ms", "setup_ms")) {
            for (List<Execucao> g : grupos.values()) {
                Execucao e = g.get(0);
                Estatisticas s = estatisticas(g);
                Double serial = mediaSerial.get(e.texto().nome() + '|' + e.palavra());
                double speedup = serial == null ? Double.NaN : serial / s.media();
                double eficiencia = e.metodo().equals("ParallelCPU") ? speedup / e.threads() : Double.NaN;
                double margem = s.margemIc95();
                csv.linha(e.texto().nome(), e.texto().tamanhoArquivoBytes(), e.texto().tamanhoArquivoBytes() / 1e6,
                        e.texto().totalPalavras(), e.palavra(), e.r().ocorrencias(), e.metodo(), e.threads(),
                        e.dispositivo(), rotulo(e.metodo(), e.threads(), e.dispositivo()), s.n(), s.media(),
                        s.desvio(), s.mediana(), s.min(), s.max(), s.cvPct(), s.media() - margem, s.media() + margem,
                        speedup, eficiencia,
                        Estatisticas.mediaSemNaN(g.stream().mapToDouble(x -> x.r().tempoKernelMs()).toArray()),
                        Estatisticas.mediaSemNaN(g.stream().mapToDouble(x -> x.r().tempoTransferenciaMs()).toArray()),
                        e.metodo().equals("ParallelGPU") ? e.setupMs() : Double.NaN);
            }
        }
    }

    private static Estatisticas estatisticas(List<Execucao> g) {
        return Estatisticas.de(g.stream().mapToDouble(x -> x.r().tempoMs()).toArray());
    }
}
