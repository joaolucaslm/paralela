package paralela;

import java.io.IOException;
import java.nio.file.Path;

import paralela.contagem.DispositivoOpenCL;
import paralela.contagem.ParallelCPU;
import paralela.contagem.ParallelGPU;
import paralela.contagem.Resultado;
import paralela.contagem.SerialCPU;
import paralela.texto.Texto;

/**
 * Os três métodos pedidos no enunciado. Cada um recebe um arquivo .txt e a palavra a ser
 * contada e devolve a contagem e o tempo da contagem.
 *
 * <p>A leitura e a normalização do arquivo ficam fora do tempo medido (são iguais para os três
 * métodos). Antes da execução medida são feitas {@value #AQUECIMENTOS} execuções de aquecimento
 * descartadas, para que o tempo não inclua a compilação JIT da JVM nem a inicialização
 * preguiçosa do driver OpenCL.</p>
 */
public final class ContadorDePalavras {

    /** Execuções descartadas antes da execução medida. */
    public static final int AQUECIMENTOS = 3;

    private ContadorDePalavras() {
    }

    /** Método SerialCPU: laço simples sobre cada palavra do texto. */
    public static Resultado serialCPU(Path arquivo, String palavra) throws IOException {
        return serialCPU(Texto.carregar(arquivo), palavra);
    }

    public static Resultado serialCPU(Texto texto, String palavra) {
        byte[] p = Texto.normalizarPalavra(palavra);
        for (int i = 0; i < AQUECIMENTOS; i++) {
            SerialCPU.contar(texto.dados(), p);
        }
        return SerialCPU.contar(texto.dados(), p);
    }

    /** Método ParallelCPU: pool de {@code threads} threads, cada uma conta uma parte do texto. */
    public static Resultado parallelCPU(Path arquivo, String palavra, int threads) throws IOException {
        return parallelCPU(Texto.carregar(arquivo), palavra, threads);
    }

    public static Resultado parallelCPU(Texto texto, String palavra, int threads) {
        byte[] p = Texto.normalizarPalavra(palavra);
        try (ParallelCPU contador = new ParallelCPU(threads)) {
            for (int i = 0; i < AQUECIMENTOS; i++) {
                contador.contar(texto.dados(), p);
            }
            return contador.contar(texto.dados(), p);
        }
    }

    /** Método ParallelGPU: OpenCL na GPU padrão (a dedicada, se houver). */
    public static Resultado parallelGPU(Path arquivo, String palavra) throws IOException {
        DispositivoOpenCL d = DispositivoOpenCL.padrao(DispositivoOpenCL.listar())
                .orElseThrow(() -> new IllegalStateException("Nenhum dispositivo OpenCL encontrado"));
        return parallelGPU(Texto.carregar(arquivo), palavra, d);
    }

    public static Resultado parallelGPU(Texto texto, String palavra, DispositivoOpenCL dispositivo) {
        byte[] p = Texto.normalizarPalavra(palavra);
        try (ParallelGPU contador = new ParallelGPU(dispositivo)) {
            for (int i = 0; i < AQUECIMENTOS; i++) {
                contador.contar(texto.dados(), p);
            }
            return contador.contar(texto.dados(), p);
        }
    }
}
