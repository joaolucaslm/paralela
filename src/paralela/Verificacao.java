package paralela;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import paralela.contagem.DispositivoOpenCL;
import paralela.contagem.ParallelCPU;
import paralela.contagem.ParallelGPU;
import paralela.contagem.SerialCPU;
import paralela.texto.Texto;

/**
 * Testes de corretude: os três métodos têm de dar exatamente a mesma contagem, e a contagem
 * esperada, em casos de borda, em textos aleatórios e nas amostras reais.
 */
final class Verificacao {

    private final List<ParallelCPU> pools = new ArrayList<>();
    private final List<ParallelGPU> gpus = new ArrayList<>();
    private int testes;
    private int falhas;

    private Verificacao() {
    }

    /** Devolve {@code true} se todos os testes passarem. */
    static boolean executar(Path amostras) throws IOException {
        Verificacao v = new Verificacao();
        try {
            v.preparar();
            v.casosDeBorda();
            v.textosAleatorios();
            v.amostrasReais(amostras);
        } finally {
            v.pools.forEach(ParallelCPU::close);
            v.gpus.forEach(ParallelGPU::close);
        }
        System.out.printf("%nVerificação: %d testes, %d falhas — %s%n", v.testes, v.falhas,
                v.falhas == 0 ? "OK" : "FALHOU");
        return v.falhas == 0;
    }

    private void preparar() {
        for (int t = 1; t <= 13; t++) {
            pools.add(new ParallelCPU(t));
        }
        try {
            for (DispositivoOpenCL d : DispositivoOpenCL.gpus(DispositivoOpenCL.listar())) {
                gpus.add(new ParallelGPU(d));
                System.out.println("Verificando também na GPU: " + d.nome());
            }
        } catch (RuntimeException | LinkageError e) {
            System.out.println("Aviso: OpenCL indisponível, GPU não verificada: " + e);
        }
    }

    private void casosDeBorda() {
        System.out.println("-- Casos de borda");
        Object[][] casos = {
            {"abc", "abc", 1L},
            {"abc abc abc", "abc", 3L},
            {"abc,abc.abc;ABC", "abc", 4L},
            {"xabc abcx abc", "abc", 1L},
            {"abcabc", "abc", 0L},
            {"", "abc", 0L},
            {"ab", "abc", 0L},
            {"   abc   ", "abc", 1L},
            {"ação Ação AÇÃO acao", "ação", 3L},
            {"“Whale”—whale’s WHALE-whale", "whale", 4L},
            {"el señor Sancho, sancho; ¡SANCHO!", "Sancho", 3L},
            {"a a a a a a a a a a a a a a a", "a", 15L},
            {"the\r\nthe\tthe", "THE", 3L},
        };
        for (Object[] c : casos) {
            Texto t = Texto.deString("caso", (String) c[0]);
            String visivel = ((String) c[0]).replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t");
            conferir("\"" + visivel + "\" / " + c[1], t.dados(), Texto.normalizarPalavra((String) c[1]), (Long) c[2]);
        }
    }

    private void textosAleatorios() {
        System.out.println("-- Textos aleatórios (200 textos, 0 a 6000 caracteres)");
        Random rnd = new Random(42);
        String[] palavras = {"a", "b", "ab", "ba", "aab", "abba"};
        String[] separadores = {" ", "  ", ",", ". ", "\n", "—"};
        int falhasAntes = falhas;
        for (int k = 0; k < 200; k++) {
            int alvo = rnd.nextInt(6000);
            StringBuilder sb = new StringBuilder();
            if (rnd.nextBoolean()) {
                sb.append(separadores[rnd.nextInt(separadores.length)]);
            }
            while (sb.length() < alvo) {
                sb.append(palavras[rnd.nextInt(palavras.length)]);
                sb.append(separadores[rnd.nextInt(separadores.length)]);
            }
            if (rnd.nextBoolean() && sb.length() > 0) {
                sb.setLength(sb.length() - 1);
            }
            Texto t = Texto.deString("aleatorio", sb.toString());
            String palavra = palavras[rnd.nextInt(palavras.length)];
            conferir(null, t.dados(), Texto.normalizarPalavra(palavra), contagemIngenua(t.dados(), palavra));
        }
        System.out.println(falhas == falhasAntes ? "   OK" : "   houve falhas");
    }

    private void amostrasReais(Path amostras) throws IOException {
        System.out.println("-- Amostras reais (valores de referência calculados à parte, em Python)");
        Object[][] casos = {
            {"Dracula.txt", "dracula", 40L},
            {"Dracula.txt", "the", 8104L},
            {"MobyDick.txt", "whale", 1244L},
            {"MobyDick.txt", "the", 14727L},
            {"DonQuixote.txt", "sancho", 2174L},
        };
        for (Object[] c : casos) {
            Path arquivo = amostras.resolve((String) c[0]);
            if (!Files.exists(arquivo)) {
                System.out.println("   (pulando, não encontrado: " + arquivo + ")");
                continue;
            }
            Texto t = Texto.carregar(arquivo);
            conferir(c[0] + " / " + c[1], t.dados(), Texto.normalizarPalavra((String) c[1]), (Long) c[2]);
        }
    }

    /** Referência independente: divide o texto normalizado em palavras e compara uma a uma. */
    private static long contagemIngenua(byte[] dados, String palavra) {
        String alvo = new String(Texto.normalizarPalavra(palavra), StandardCharsets.UTF_8);
        long n = 0;
        for (String w : new String(dados, StandardCharsets.UTF_8).split(" ")) {
            if (w.equals(alvo)) {
                n++;
            }
        }
        return n;
    }

    private void conferir(String nome, byte[] texto, byte[] palavra, long esperado) {
        List<String> erros = new ArrayList<>();
        long serial = SerialCPU.contar(texto, palavra).ocorrencias();
        if (serial != esperado) {
            erros.add("SerialCPU=" + serial);
        }
        for (ParallelCPU pool : pools) {
            long c = pool.contar(texto, palavra).ocorrencias();
            if (c != esperado) {
                erros.add("ParallelCPU(" + pool.threads() + ")=" + c);
            }
        }
        for (ParallelGPU g : gpus) {
            long c = g.contar(texto, palavra).ocorrencias();
            if (c != esperado) {
                erros.add("ParallelGPU(" + g.dispositivo().nomeCurto() + ")=" + c);
            }
        }
        testes++;
        if (!erros.isEmpty()) {
            falhas++;
        }
        if (nome != null || !erros.isEmpty()) {
            String rotulo = nome != null ? nome : "texto aleatório (" + texto.length + " bytes)";
            System.out.printf("   %-4s %s → esperado %d %s%n", erros.isEmpty() ? "OK" : "FALHA", rotulo, esperado,
                    erros.isEmpty() ? "" : erros);
        }
    }
}
