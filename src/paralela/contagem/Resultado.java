package paralela.contagem;

/**
 * Resultado de uma contagem.
 *
 * @param ocorrencias          quantas vezes a palavra apareceu
 * @param tempoMs              tempo total da contagem em milissegundos (na GPU inclui alocação,
 *                             transferência para o dispositivo, kernel e leitura do resultado)
 * @param tempoKernelMs        só para GPU: tempo de execução do kernel (profiling OpenCL); NaN nos demais
 * @param tempoTransferenciaMs só para GPU: tempo de cópia do texto para a GPU (profiling); NaN nos demais
 */
public record Resultado(long ocorrencias, double tempoMs, double tempoKernelMs, double tempoTransferenciaMs) {

    public static Resultado cpu(long ocorrencias, long nanos) {
        return new Resultado(ocorrencias, nanos / 1e6, Double.NaN, Double.NaN);
    }
}
