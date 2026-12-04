package paralela;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import paralela.benchmark.Benchmark;
import paralela.benchmark.GeradorDeDados;
import paralela.contagem.DispositivoOpenCL;
import paralela.contagem.ParallelGPU;
import paralela.contagem.Resultado;
import paralela.graficos.ExportadorPNG;
import paralela.graficos.GraficosApp;
import paralela.texto.Texto;

/** Linha de comando do projeto. Rode sem argumentos para ver o uso. */
public final class Main {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final Set<String> FLAGS = Set.of("sem-gpu", "sem-gerados", "exportar");

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            uso();
            return;
        }
        Argumentos a = Argumentos.de(args);
        switch (args[0]) {
            case "contar" -> contar(a);
            case "benchmark" -> benchmark(a);
            case "graficos" -> graficos(a);
            case "dispositivos" -> dispositivos();
            case "verificar" -> System.exit(Verificacao.executar(Path.of(a.op("amostras", "amostras"))) ? 0 : 1);
            case "gerar-dados" -> {
                for (int f : a.inteiros("fatores", "5,25")) {
                    System.out.println(GeradorDeDados.gerar(Path.of(a.op("amostras", "amostras")), f));
                }
            }
            default -> {
                System.err.println("Comando desconhecido: " + args[0]);
                uso();
                System.exit(2);
            }
        }
    }

    private static void uso() {
        System.out.println("""
                Uso: java -jar out/paralela.jar <comando> [opções]

                  contar <arquivo.txt> <palavra> [--threads N] [--dispositivo I]
                      Conta a palavra com SerialCPU, ParallelCPU e ParallelGPU e mostra o tempo de cada um.
                      --threads: threads do ParallelCPU (padrão: nº de processadores lógicos)
                      --dispositivo: índice OpenCL (veja 'dispositivos'; padrão: GPU dedicada)

                  benchmark [--execucoes 10] [--aquecimento 3] [--threads 1,2,4,6,8,12]
                            [--local-size 256] [--saida resultados] [--sem-gpu] [--sem-gerados]
                      Executa todas as combinações e grava resultados/execucoes.csv, resumo.csv e ambiente.txt.

                  graficos [--resumo resultados/resumo.csv] [--exportar] [--saida docs/graficos]
                      Abre os gráficos numa janela Swing; com --exportar, grava os PNG sem abrir janela.

                  dispositivos        Lista os dispositivos OpenCL.
                  verificar           Testes de corretude (os 3 métodos têm de concordar).
                  gerar-dados [--fatores 5,25]   Gera amostras/geradas/Livros-xN.txt.
                """);
    }

    // ---- contar ----

    private static void contar(Argumentos a) throws Exception {
        if (a.posicionais.size() < 3) {
            System.err.println("Uso: contar <arquivo.txt> <palavra> [--threads N] [--dispositivo I]");
            System.exit(2);
        }
        Path arquivo = Path.of(a.posicionais.get(1));
        String palavra = a.posicionais.get(2);
        int threads = Integer.parseInt(a.op("threads", String.valueOf(Runtime.getRuntime().availableProcessors())));

        Texto texto = Texto.carregar(arquivo);
        System.out.printf(PT_BR, "Arquivo: %s (%.2f MB, %,d palavras) — palavra: \"%s\"%n%n",
                arquivo, texto.tamanhoArquivoBytes() / 1e6, texto.totalPalavras(), palavra);

        Resultado s = ContadorDePalavras.serialCPU(texto, palavra);
        System.out.println(linha("SerialCPU", s, ""));

        Resultado p = ContadorDePalavras.parallelCPU(texto, palavra, threads);
        System.out.println(linha("ParallelCPU", p, "   (" + threads + " threads)"));

        try {
            List<DispositivoOpenCL> todos = DispositivoOpenCL.listar();
            DispositivoOpenCL d = a.opcoes.containsKey("dispositivo")
                    ? todos.get(Integer.parseInt(a.op("dispositivo", "0")))
                    : DispositivoOpenCL.padrao(todos)
                            .orElseThrow(() -> new IllegalStateException("nenhum dispositivo OpenCL encontrado"));
            Resultado g = ContadorDePalavras.parallelGPU(texto, palavra, d);
            System.out.println(linha("ParallelGPU", g, String.format(PT_BR, "   (%s; kernel %.3f ms; cópia %.3f ms)",
                    d.nomeCurto(), g.tempoKernelMs(), g.tempoTransferenciaMs())));
        } catch (RuntimeException | LinkageError e) {
            System.out.println("ParallelGPU: indisponível — " + e.getMessage());
        }
    }

    private static String linha(String metodo, Resultado r, String detalhe) {
        return String.format(PT_BR, "%s: %d ocorrências em %.3f ms%s", metodo, r.ocorrencias(), r.tempoMs(), detalhe);
    }

    // ---- benchmark ----

    private static void benchmark(Argumentos a) throws Exception {
        Path amostras = Path.of(a.op("amostras", "amostras"));
        Benchmark.Configuracao cfg = new Benchmark.Configuracao(
                Integer.parseInt(a.op("execucoes", "10")),
                Integer.parseInt(a.op("aquecimento", "3")),
                a.inteiros("threads", "1,2,4,6,8,12"),
                !a.flag("sem-gpu"),
                Integer.parseInt(a.op("local-size", String.valueOf(ParallelGPU.LOCAL_SIZE_PADRAO))),
                Path.of(a.op("saida", "resultados")));
        Benchmark.executar(cfg, Benchmark.conjuntosPadrao(amostras, !a.flag("sem-gerados")));
    }

    // ---- gráficos ----

    private static void graficos(Argumentos a) throws Exception {
        Path resumo = Path.of(a.op("resumo", "resultados/resumo.csv"));
        if (!Files.exists(resumo)) {
            System.err.println("Arquivo não encontrado: " + resumo + " (rode o benchmark antes)");
            System.exit(1);
        }
        if (a.flag("exportar")) {
            for (Path png : ExportadorPNG.exportar(resumo, Path.of(a.op("saida", "docs/graficos")))) {
                System.out.println("Gerado " + png);
            }
        } else {
            GraficosApp.abrir(resumo);
        }
    }

    // ---- dispositivos ----

    private static void dispositivos() {
        try {
            List<DispositivoOpenCL> todos = DispositivoOpenCL.listar();
            if (todos.isEmpty()) {
                System.out.println("Nenhum dispositivo OpenCL encontrado.");
            }
            todos.forEach(System.out::println);
            DispositivoOpenCL.padrao(todos).ifPresent(d -> System.out.println("\nPadrão para ParallelGPU: [" + d.indice() + "] " + d.nome()));
        } catch (RuntimeException | LinkageError e) {
            System.out.println("OpenCL indisponível: " + e);
        }
    }

    // ---- argumentos ----

    private record Argumentos(List<String> posicionais, Map<String, String> opcoes) {

        static Argumentos de(String[] args) {
            List<String> pos = new ArrayList<>();
            Map<String, String> op = new HashMap<>();
            for (int i = 0; i < args.length; i++) {
                if (args[i].startsWith("--")) {
                    String chave = args[i].substring(2);
                    if (FLAGS.contains(chave) || i + 1 >= args.length) {
                        op.put(chave, "true");
                    } else {
                        op.put(chave, args[++i]);
                    }
                } else {
                    pos.add(args[i]);
                }
            }
            return new Argumentos(pos, op);
        }

        String op(String chave, String padrao) {
            return opcoes.getOrDefault(chave, padrao);
        }

        boolean flag(String chave) {
            return opcoes.containsKey(chave);
        }

        List<Integer> inteiros(String chave, String padrao) {
            List<Integer> l = new ArrayList<>();
            for (String s : op(chave, padrao).split(",")) {
                l.add(Integer.parseInt(s.strip()));
            }
            return l;
        }
    }
}
