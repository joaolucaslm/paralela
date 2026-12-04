package paralela.texto;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Texto já normalizado, pronto para os três contadores.
 *
 * <p>Regra de "palavra" usada por todos os métodos (garante contagens idênticas):
 * cada code point que é letra ou dígito ({@link Character#isLetterOrDigit(int)}) é
 * convertido para minúsculas; qualquer outro caractere (espaço, pontuação, aspas,
 * travessão, apóstrofo...) vira o byte separador {@code ' '}. O resultado é codificado
 * em UTF-8. Assim, uma palavra é uma sequência máxima de bytes diferentes de {@code ' '},
 * e letras acentuadas (á, ñ, ç) continuam dentro da palavra como bytes &ge; 0x80.</p>
 */
public final class Texto {

    /** Único separador de palavras no texto normalizado. */
    public static final byte SEPARADOR = ' ';

    private final String nome;
    private final long tamanhoArquivoBytes;
    private final byte[] dados;
    private final long totalPalavras;
    private final double tempoCargaMs;

    private Texto(String nome, long tamanhoArquivoBytes, byte[] dados, double tempoCargaMs) {
        this.nome = nome;
        this.tamanhoArquivoBytes = tamanhoArquivoBytes;
        this.dados = dados;
        this.totalPalavras = contarPalavras(dados);
        this.tempoCargaMs = tempoCargaMs;
    }

    /** Lê o arquivo (UTF-8) e normaliza. O tempo de carga é registrado à parte, fora da contagem. */
    public static Texto carregar(Path arquivo) throws IOException {
        long t0 = System.nanoTime();
        byte[] bruto = Files.readAllBytes(arquivo);
        byte[] normalizado = normalizar(new String(bruto, StandardCharsets.UTF_8));
        double ms = (System.nanoTime() - t0) / 1e6;
        String nome = arquivo.getFileName().toString().replaceFirst("\\.txt$", "");
        return new Texto(nome, bruto.length, normalizado, ms);
    }

    /** Cria um texto a partir de uma String em memória (usado na verificação). */
    public static Texto deString(String nome, String conteudo) {
        byte[] normalizado = normalizar(conteudo);
        return new Texto(nome, conteudo.getBytes(StandardCharsets.UTF_8).length, normalizado, 0);
    }

    /**
     * Aplica a regra de palavra: letra/dígito em minúsculas, todo o resto vira {@code ' '}.
     * Codifica direto em UTF-8 num array que cresce se necessário.
     */
    public static byte[] normalizar(String s) {
        byte[] saida = new byte[s.length() + 16];
        int n = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (n + 4 > saida.length) {
                saida = Arrays.copyOf(saida, saida.length + (saida.length >> 1) + 16);
            }
            if (!Character.isLetterOrDigit(cp)) {
                saida[n++] = SEPARADOR;
                continue;
            }
            cp = Character.toLowerCase(cp);
            if (cp < 0x80) {
                saida[n++] = (byte) cp;
            } else if (cp < 0x800) {
                saida[n++] = (byte) (0xC0 | (cp >> 6));
                saida[n++] = (byte) (0x80 | (cp & 0x3F));
            } else if (cp < 0x10000) {
                saida[n++] = (byte) (0xE0 | (cp >> 12));
                saida[n++] = (byte) (0x80 | ((cp >> 6) & 0x3F));
                saida[n++] = (byte) (0x80 | (cp & 0x3F));
            } else {
                saida[n++] = (byte) (0xF0 | (cp >> 18));
                saida[n++] = (byte) (0x80 | ((cp >> 12) & 0x3F));
                saida[n++] = (byte) (0x80 | ((cp >> 6) & 0x3F));
                saida[n++] = (byte) (0x80 | (cp & 0x3F));
            }
        }
        return Arrays.copyOf(saida, n);
    }

    /**
     * Normaliza a palavra buscada com a mesma regra do texto.
     *
     * @throws IllegalArgumentException se ficar vazia ou tiver mais de uma palavra
     */
    public static byte[] normalizarPalavra(String palavra) {
        byte[] p = normalizar(palavra.strip());
        if (p.length == 0) {
            throw new IllegalArgumentException("A palavra buscada está vazia ou não tem letras/dígitos: \"" + palavra + "\"");
        }
        for (byte b : p) {
            if (b == SEPARADOR) {
                throw new IllegalArgumentException("Informe uma única palavra (só letras/dígitos): \"" + palavra + "\"");
            }
        }
        return p;
    }

    private static long contarPalavras(byte[] t) {
        long total = 0;
        boolean dentro = false;
        for (byte b : t) {
            if (b == SEPARADOR) {
                dentro = false;
            } else if (!dentro) {
                dentro = true;
                total++;
            }
        }
        return total;
    }

    public String nome() { return nome; }

    /** Tamanho do arquivo original em bytes. */
    public long tamanhoArquivoBytes() { return tamanhoArquivoBytes; }

    /** Texto normalizado (não modificar). */
    public byte[] dados() { return dados; }

    public long totalPalavras() { return totalPalavras; }

    public double tempoCargaMs() { return tempoCargaMs; }
}
