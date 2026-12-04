package paralela.graficos;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Monta os gráficos do relatório a partir do resumo do benchmark. */
final class Graficos {

    /**
     * Uma configuração comparada nos gráficos. A cor segue a configuração em todos os gráficos:
     * SerialCPU = azul, ParallelCPU = laranja, 1ª GPU = água, 2ª GPU = amarelo.
     */
    private record Config(String nome, String metodo, Integer threads, String dispositivo, Color cor) {
    }

    private Graficos() {
    }

    static List<Grafico> criar(Dados d) {
        List<Grafico> l = new ArrayList<>();
        l.add(tempoPorTamanho(d));
        l.add(speedupPorArquivo(d));
        l.add(speedupPorThreads(d));
        if (!d.gpus().isEmpty()) {
            l.add(composicaoGpu(d));
        }
        l.add(palavraFrequenteRara(d));
        return l;
    }

    static String nomeAba(Grafico g) {
        return switch (g.id) {
            case "1_tempo_por_tamanho" -> "Tempo × tamanho";
            case "2_speedup_por_arquivo" -> "Speedup por arquivo";
            case "3_speedup_por_threads" -> "Speedup × threads";
            case "4_composicao_gpu" -> "GPU: composição do tempo";
            case "5_palavra_frequente_rara" -> "Palavra frequente × rara";
            default -> g.id;
        };
    }

    private static List<Config> configs(Dados d) {
        List<Config> c = new ArrayList<>();
        c.add(new Config("SerialCPU", "SerialCPU", 1, "CPU", Tema.CATEGORICA[0]));
        int t = d.maxThreads();
        if (t > 0) {
            c.add(new Config("ParallelCPU (" + t + " threads)", "ParallelCPU", t, "CPU", Tema.CATEGORICA[1]));
        }
        List<String> gpus = d.gpus();
        for (int i = 0; i < gpus.size() && i < 6; i++) {
            c.add(new Config("ParallelGPU (" + gpus.get(i) + ")", "ParallelGPU", null, gpus.get(i), Tema.CATEGORICA[2 + i]));
        }
        return c;
    }

    private static String dica(Dados.Linha x, String nomeConfig) {
        return "<b>" + x.arquivo() + "</b> (" + Tema.num(x.tamanhoMb(), 2) + " MB) — palavra \"" + x.palavra() + "\"<br>"
                + nomeConfig + ": <b>" + Tema.ms(x.media()) + "</b> (média de " + x.n() + ")<br>"
                + "IC 95%: " + Tema.ms(x.ic95Inf()) + " a " + Tema.ms(x.ic95Sup()) + " · CV " + Tema.num(x.cv(), 1) + "%<br>"
                + "Speedup vs SerialCPU: " + Tema.num(x.speedup(), 2) + "×<br>"
                + Tema.num(x.ocorrencias(), 0) + " ocorrências";
    }

    // 1. Tempo médio × tamanho do arquivo (log-log)
    private static Grafico tempoPorTamanho(Dados d) {
        List<GraficoLinhas.Serie> series = new ArrayList<>();
        for (Config c : configs(d)) {
            List<GraficoLinhas.Ponto> pts = new ArrayList<>();
            for (String a : d.arquivos()) {
                d.buscar(a, d.palavraFrequente(a), c.metodo(), c.threads(), c.dispositivo()).ifPresent(x ->
                        pts.add(new GraficoLinhas.Ponto(x.tamanhoMb(), x.media(), x.ic95Inf(), x.ic95Sup(), dica(x, c.nome()))));
            }
            series.add(new GraficoLinhas.Serie(c.nome(), c.cor(), pts));
        }
        return new GraficoLinhas("1_tempo_por_tamanho", "Tempo de contagem × tamanho do arquivo",
                "Média de " + d.execucoesPorConfiguracao() + " execuções por ponto, palavra mais frequente de cada arquivo."
                        + "\nEscalas logarítmicas nos dois eixos; traço vertical = intervalo de confiança de 95%.",
                "Tamanho do arquivo (MB, escala log)", "Tempo médio (ms, escala log)", true, true, null, series, null);
    }

    // 2. Speedup por arquivo (colunas agrupadas)
    private static Grafico speedupPorArquivo(Dados d) {
        List<String> cats = new ArrayList<>();
        for (String a : d.arquivos()) {
            cats.add(a + "\n" + Tema.num(d.tamanhoMb(a), 2) + " MB");
        }
        List<GraficoBarras.Serie> series = new ArrayList<>();
        for (Config c : configs(d)) {
            if (c.metodo().equals("SerialCPU")) {
                continue;
            }
            int n = d.arquivos().size();
            double[] v = new double[n];
            String[] dicas = new String[n];
            for (int i = 0; i < n; i++) {
                String a = d.arquivos().get(i);
                Optional<Dados.Linha> x = d.buscar(a, d.palavraFrequente(a), c.metodo(), c.threads(), c.dispositivo());
                v[i] = x.map(Dados.Linha::speedup).orElse(Double.NaN);
                dicas[i] = x.map(y -> dica(y, c.nome())).orElse("");
            }
            series.add(new GraficoBarras.Serie(c.nome(), c.cor(), v, null, null, dicas));
        }
        return new GraficoBarras("2_speedup_por_arquivo", "Speedup em relação ao SerialCPU, por arquivo",
                "Speedup = tempo médio do SerialCPU ÷ tempo médio do método (palavra mais frequente de cada arquivo)."
                        + "\nAcima da linha de 1× o método é mais rápido que o serial.",
                "Speedup (×)", cats, series, 1.0, "SerialCPU = 1×", v -> Tema.num(v, v < 10 ? 2 : 1) + "×");
    }

    // 3. Speedup do ParallelCPU × nº de threads
    private static Grafico speedupPorThreads(Dados d) {
        List<String> arquivos = d.arquivos();
        List<GraficoLinhas.Serie> series = new ArrayList<>();
        for (int i = 0; i < arquivos.size(); i++) {
            String a = arquivos.get(i);
            String nome = a + " (" + Tema.num(d.tamanhoMb(a), 1) + " MB)";
            List<GraficoLinhas.Ponto> pts = new ArrayList<>();
            for (int t : d.threads()) {
                d.buscar(a, d.palavraFrequente(a), "ParallelCPU", t, "CPU").ifPresent(x -> pts.add(new GraficoLinhas.Ponto(
                        t, x.speedup(), dica(x, "ParallelCPU (" + t + " threads)")
                                + "<br>Eficiência: " + Tema.num(100 * x.eficiencia(), 0) + "%")));
            }
            // rampa ordinal: arquivo maior = azul mais escuro
            int passo = arquivos.size() == 1 ? 2
                    : (int) Math.round((double) i * (Tema.RAMPA_AZUL.length - 1) / (arquivos.size() - 1));
            series.add(new GraficoLinhas.Serie(nome, Tema.RAMPA_AZUL[passo], pts));
        }
        List<Double> marcas = d.threads().stream().map(Integer::doubleValue).toList();
        List<GraficoLinhas.Ponto> ideal = new ArrayList<>();
        for (double t : marcas) {
            ideal.add(new GraficoLinhas.Ponto(t, t, ""));
        }
        return new GraficoLinhas("3_speedup_por_threads", "Speedup do ParallelCPU × número de threads",
                "Speedup = tempo médio do SerialCPU ÷ tempo médio do ParallelCPU (palavra mais frequente de cada arquivo)."
                        + "\nAzul mais escuro = arquivo maior. Linha cinza = speedup ideal (linear).",
                "Threads no pool", "Speedup (×)", false, false, marcas, series,
                new GraficoLinhas.Referencia("ideal", ideal));
    }

    // 4. Composição do tempo na GPU (100% empilhado)
    private static Grafico composicaoGpu(Dados d) {
        List<GraficoEmpilhado.Linha> linhas = new ArrayList<>();
        for (String g : d.gpus()) {
            for (String a : d.arquivos()) {
                d.buscar(a, d.palavraFrequente(a), "ParallelGPU", null, g).ifPresent(x -> linhas.add(new GraficoEmpilhado.Linha(
                        a + " (" + Tema.num(x.tamanhoMb(), 1) + " MB)",
                        g + " · total " + Tema.ms(x.media()),
                        new double[] {x.kernel(), x.transferencia(), Math.max(0, x.media() - x.kernel() - x.transferencia())})));
            }
        }
        return new GraficoEmpilhado("4_composicao_gpu", "ParallelGPU: onde o tempo de uma contagem é gasto",
                "Kernel e cópia medidos com o profiling de eventos do OpenCL; \"demais custos\" = tempo total − kernel − cópia"
                        + "\n(alocação/liberação de buffers, chamadas ao driver, leitura do resultado). Não inclui o setup (feito uma vez).",
                new String[] {"Execução do kernel", "Cópia do texto para a GPU", "Demais custos"},
                new Color[] {Tema.CATEGORICA[0], Tema.CATEGORICA[1], Tema.CATEGORICA[2]}, linhas);
    }

    // 5. Palavra frequente × rara no maior arquivo
    private static Grafico palavraFrequenteRara(Dados d) {
        List<String> arquivos = d.arquivos();
        String a = arquivos.get(arquivos.size() - 1);
        String freq = d.palavraFrequente(a);
        String rara = d.palavraRara(a);
        List<Config> cs = configs(d);
        List<String> cats = new ArrayList<>();
        for (Config c : cs) {
            cats.add(c.nome().replace(" (", "\n("));
        }
        List<GraficoBarras.Serie> series = new ArrayList<>();
        String[] palavras = {freq, rara};
        Color[] cores = {Tema.RAMPA_AZUL[3], Tema.RAMPA_AZUL[0]};
        for (int k = 0; k < 2; k++) {
            String p = palavras[k];
            double[] v = new double[cs.size()];
            double[] inf = new double[cs.size()];
            double[] sup = new double[cs.size()];
            String[] dicas = new String[cs.size()];
            for (int i = 0; i < cs.size(); i++) {
                Config c = cs.get(i);
                Optional<Dados.Linha> x = d.buscar(a, p, c.metodo(), c.threads(), c.dispositivo());
                v[i] = x.map(Dados.Linha::media).orElse(Double.NaN);
                inf[i] = x.map(Dados.Linha::ic95Inf).orElse(Double.NaN);
                sup[i] = x.map(Dados.Linha::ic95Sup).orElse(Double.NaN);
                dicas[i] = x.map(y -> dica(y, c.nome())).orElse("");
            }
            String nome = (k == 0 ? "Frequente: \"" : "Rara: \"") + p + "\" (" + Tema.num(d.ocorrencias(a, p), 0) + " ocorrências)";
            series.add(new GraficoBarras.Serie(nome, cores[k], v, inf, sup, dicas));
        }
        return new GraficoBarras("5_palavra_frequente_rara", "Palavra frequente × palavra rara (maior arquivo)",
                "Arquivo " + a + " (" + Tema.num(d.tamanhoMb(a), 1) + " MB). Tempo médio de "
                        + d.execucoesPorConfiguracao() + " execuções; traço = intervalo de confiança de 95%.",
                "Tempo médio (ms)", cats, series, null, null, Tema::ms);
    }
}
