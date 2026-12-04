package paralela.benchmark;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Gera arquivos maiores a partir das amostras: os três livros concatenados e repetidos
 * {@code fator} vezes. Como o conteúdo é repetido, a contagem esperada é exatamente
 * {@code fator} vezes a soma das contagens nos três livros, o que facilita conferir os resultados.
 */
public final class GeradorDeDados {

    public static final List<String> LIVROS = List.of("Dracula.txt", "MobyDick.txt", "DonQuixote.txt");

    private GeradorDeDados() {
    }

    /** Devolve o arquivo {@code amostras/geradas/Livros-x<fator>.txt}, gerando-o se não existir. */
    public static Path gerar(Path pastaAmostras, int fator) throws IOException {
        Path destino = pastaAmostras.resolve("geradas").resolve("Livros-x" + fator + ".txt");
        List<byte[]> partes = new ArrayList<>();
        long tamanhoEsperado = 0;
        byte[] quebra = "\n".getBytes(StandardCharsets.UTF_8);
        for (String livro : LIVROS) {
            byte[] b = Files.readAllBytes(pastaAmostras.resolve(livro));
            partes.add(b);
            tamanhoEsperado += b.length + quebra.length;
        }
        tamanhoEsperado *= fator;
        if (Files.exists(destino) && Files.size(destino) == tamanhoEsperado) {
            return destino;
        }
        Files.createDirectories(destino.getParent());
        try (OutputStream out = Files.newOutputStream(destino)) {
            for (int i = 0; i < fator; i++) {
                for (byte[] b : partes) {
                    out.write(b);
                    out.write(quebra);
                }
            }
        }
        System.out.printf("Gerado %s (%.1f MB)%n", destino, tamanhoEsperado / 1e6);
        return destino;
    }
}
