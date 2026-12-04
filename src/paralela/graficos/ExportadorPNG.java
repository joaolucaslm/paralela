package paralela.graficos;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/** Renderiza os mesmos gráficos da janela Swing em arquivos PNG (sem abrir janela). */
public final class ExportadorPNG {

    private static final int ESCALA = 2;

    private ExportadorPNG() {
    }

    public static List<Path> exportar(Path resumo, Path pasta) throws IOException {
        System.setProperty("java.awt.headless", "true");
        Dados dados = Dados.ler(resumo);
        Files.createDirectories(pasta);
        List<Path> gerados = new ArrayList<>();
        for (Grafico g : Graficos.criar(dados)) {
            Dimension tam = g.getPreferredSize();
            BufferedImage img = new BufferedImage(tam.width * ESCALA, tam.height * ESCALA, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = img.createGraphics();
            Tema.configurar(g2);
            g2.scale(ESCALA, ESCALA);
            g.desenhar(g2, tam.width, tam.height);
            g2.dispose();
            Path arquivo = pasta.resolve(g.id + ".png");
            ImageIO.write(img, "png", arquivo.toFile());
            gerados.add(arquivo);
        }
        return gerados;
    }
}
