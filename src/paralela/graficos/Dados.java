package paralela.graficos;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import paralela.benchmark.Csv;

/** Conteúdo de {@code resultados/resumo.csv}, com consultas usadas pelos gráficos. */
final class Dados {

    record Linha(String arquivo, double tamanhoMb, long totalPalavras, String palavra, long ocorrencias,
                 String metodo, Integer threads, String dispositivo, String rotulo, int n, double media,
                 double desvio, double mediana, double min, double max, double cv, double ic95Inf, double ic95Sup,
                 double speedup, double eficiencia, double kernel, double transferencia, double setup) {
    }

    final List<Linha> linhas;

    private Dados(List<Linha> linhas) {
        this.linhas = linhas;
    }

    static Dados ler(Path resumo) throws IOException {
        List<Linha> l = new ArrayList<>();
        for (Map<String, String> r : Csv.ler(resumo)) {
            l.add(new Linha(r.get("arquivo"), num(r.get("tamanho_mb")), (long) num(r.get("total_palavras")),
                    r.get("palavra"), (long) num(r.get("ocorrencias")), r.get("metodo"),
                    r.get("threads").isEmpty() ? null : Integer.valueOf(r.get("threads")), r.get("dispositivo"),
                    r.get("rotulo"), (int) num(r.get("n")), num(r.get("media_ms")), num(r.get("desvio_ms")),
                    num(r.get("mediana_ms")), num(r.get("min_ms")), num(r.get("max_ms")), num(r.get("cv_pct")),
                    num(r.get("ic95_inf_ms")), num(r.get("ic95_sup_ms")), num(r.get("speedup")),
                    num(r.get("eficiencia")), num(r.get("media_kernel_ms")), num(r.get("media_transferencia_ms")),
                    num(r.get("setup_ms"))));
        }
        return new Dados(l);
    }

    /** Arquivos do menor para o maior. */
    List<String> arquivos() {
        return linhas.stream().sorted(Comparator.comparingDouble(Linha::tamanhoMb))
                .map(Linha::arquivo).distinct().toList();
    }

    double tamanhoMb(String arquivo) {
        return linhas.stream().filter(x -> x.arquivo().equals(arquivo)).findFirst().map(Linha::tamanhoMb).orElse(Double.NaN);
    }

    String palavraFrequente(String arquivo) {
        return linhas.stream().filter(x -> x.arquivo().equals(arquivo))
                .max(Comparator.comparingLong(Linha::ocorrencias)).map(Linha::palavra).orElse("");
    }

    String palavraRara(String arquivo) {
        return linhas.stream().filter(x -> x.arquivo().equals(arquivo))
                .min(Comparator.comparingLong(Linha::ocorrencias)).map(Linha::palavra).orElse("");
    }

    long ocorrencias(String arquivo, String palavra) {
        return linhas.stream().filter(x -> x.arquivo().equals(arquivo) && x.palavra().equals(palavra))
                .findFirst().map(Linha::ocorrencias).orElse(0L);
    }

    List<Integer> threads() {
        return linhas.stream().filter(x -> x.metodo().equals("ParallelCPU")).map(Linha::threads)
                .distinct().sorted().toList();
    }

    int maxThreads() {
        List<Integer> t = threads();
        return t.isEmpty() ? 0 : t.get(t.size() - 1);
    }

    List<String> gpus() {
        LinkedHashSet<String> s = new LinkedHashSet<>();
        linhas.stream().filter(x -> x.metodo().equals("ParallelGPU")).forEach(x -> s.add(x.dispositivo()));
        return new ArrayList<>(s);
    }

    int execucoesPorConfiguracao() {
        return linhas.isEmpty() ? 0 : linhas.get(0).n();
    }

    Optional<Linha> buscar(String arquivo, String palavra, String metodo, Integer threads, String dispositivo) {
        return linhas.stream().filter(x -> x.arquivo().equals(arquivo) && x.palavra().equals(palavra)
                && x.metodo().equals(metodo) && Objects.equals(x.threads(), threads)
                && x.dispositivo().equals(dispositivo)).findFirst();
    }

    private static double num(String s) {
        return s == null || s.isEmpty() ? Double.NaN : Double.parseDouble(s);
    }
}
