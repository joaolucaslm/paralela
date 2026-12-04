package paralela.contagem;

import java.util.Arrays;

import paralela.texto.Texto;

/**
 * Versão serial na CPU: um único laço percorre o texto palavra por palavra e compara cada
 * palavra com a palavra buscada.
 */
public final class SerialCPU {

    private SerialCPU() {
    }

    /** Conta as ocorrências de {@code palavra} em todo o texto normalizado. */
    public static Resultado contar(byte[] texto, byte[] palavra) {
        long t0 = System.nanoTime();
        long total = contarIntervalo(texto, 0, texto.length, palavra);
        return Resultado.cpu(total, System.nanoTime() - t0);
    }

    /**
     * Laço simples sobre as palavras do intervalo {@code [inicio, fim)}.
     *
     * <p>Pressupõe que as fronteiras não cortam palavras: {@code inicio} é 0 ou vem logo
     * após um separador, e {@code fim} é o fim do texto ou a posição de um separador.
     * É o mesmo laço usado por cada thread do {@link ParallelCPU}.</p>
     */
    static long contarIntervalo(byte[] t, int inicio, int fim, byte[] palavra) {
        final int m = palavra.length;
        long ocorrencias = 0;
        int i = inicio;
        while (i < fim) {
            // pula separadores
            while (i < fim && t[i] == Texto.SEPARADOR) {
                i++;
            }
            if (i >= fim) {
                break;
            }
            // delimita a palavra [s, i)
            int s = i;
            while (i < fim && t[i] != Texto.SEPARADOR) {
                i++;
            }
            if (i - s == m && Arrays.equals(t, s, i, palavra, 0, m)) {
                ocorrencias++;
            }
        }
        return ocorrencias;
    }
}
