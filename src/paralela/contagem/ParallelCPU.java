package paralela.contagem;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import paralela.texto.Texto;

/**
 * Versão paralela na CPU: um pool fixo de {@code threads} threads; o texto é dividido em
 * {@code threads} partes de tamanho aproximadamente igual e cada parte é contada por uma
 * tarefa, com o mesmo laço da versão serial. As contagens parciais são somadas no final.
 *
 * <p>Cada fronteira entre partes é deslocada para frente até o próximo separador, de modo que
 * nenhuma palavra é cortada ao meio (ela fica inteira na parte da esquerda).</p>
 *
 * <p>O pool é criado uma vez e reutilizado entre contagens; feche com {@link #close()}.</p>
 */
public final class ParallelCPU implements AutoCloseable {

    private final int threads;
    private final ExecutorService pool;

    public ParallelCPU(int threads) {
        if (threads < 1) {
            throw new IllegalArgumentException("O número de threads deve ser >= 1: " + threads);
        }
        this.threads = threads;
        AtomicInteger seq = new AtomicInteger();
        this.pool = Executors.newFixedThreadPool(threads, r -> {
            Thread th = new Thread(r, "contador-" + seq.incrementAndGet());
            th.setDaemon(true);
            return th;
        });
    }

    public int threads() {
        return threads;
    }

    public Resultado contar(byte[] texto, byte[] palavra) {
        long t0 = System.nanoTime();
        final int n = texto.length;
        final int partes = threads;
        List<Future<Long>> parciais = new ArrayList<>(partes);

        int inicio = 0;
        for (int k = 1; k <= partes; k++) {
            int fim = (k == partes) ? n : proximoSeparador(texto, (int) ((long) n * k / partes));
            fim = Math.max(fim, inicio);
            final int a = inicio;
            final int b = fim;
            parciais.add(pool.submit(() -> SerialCPU.contarIntervalo(texto, a, b, palavra)));
            inicio = fim;
        }

        long total = 0;
        try {
            for (Future<Long> f : parciais) {
                total += f.get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Contagem interrompida", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Falha numa thread de contagem", e.getCause());
        }
        return Resultado.cpu(total, System.nanoTime() - t0);
    }

    /** Avança {@code i} até um separador (ou o fim do texto), para não cortar uma palavra. */
    private static int proximoSeparador(byte[] t, int i) {
        while (i < t.length && t[i] != Texto.SEPARADOR) {
            i++;
        }
        return i;
    }

    @Override
    public void close() {
        pool.shutdownNow();
    }
}
