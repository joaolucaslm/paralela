package paralela.graficos;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JPanel;
import javax.swing.ToolTipManager;

/**
 * Base dos gráficos: título, subtítulo, legenda e dicas (tooltip) ao passar o mouse.
 * O mesmo método {@link #desenhar} pinta na tela (Swing) e no PNG exportado.
 */
abstract class Grafico extends JPanel {

    /** Item da legenda: {@code linha} = chave de linha com ponto; senão quadrado. */
    record ItemLegenda(String nome, Color cor, boolean linha) {
    }

    private record Alvo(Rectangle2D area, String dica) {
    }

    final String id;
    final String titulo;
    final String subtitulo;
    private final List<Alvo> alvos = new ArrayList<>();

    Grafico(String id, String titulo, String subtitulo, int largura, int altura) {
        this.id = id;
        this.titulo = titulo;
        this.subtitulo = subtitulo;
        setBackground(Tema.SUPERFICIE);
        setPreferredSize(new Dimension(largura, altura));
        if (!GraphicsEnvironment.isHeadless()) {
            setToolTipText("");
            ToolTipManager.sharedInstance().setInitialDelay(80);
            ToolTipManager.sharedInstance().setDismissDelay(20_000);
        }
    }

    abstract List<ItemLegenda> legenda();

    /** Desenha a área de dados dentro de {@code area} (abaixo do título e da legenda). */
    abstract void desenharPlot(Graphics2D g, Rectangle area);

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        Tema.configurar(g2);
        desenhar(g2, getWidth(), getHeight());
        g2.dispose();
    }

    final void desenhar(Graphics2D g, int w, int h) {
        alvos.clear();
        g.setColor(Tema.SUPERFICIE);
        g.fillRect(0, 0, w, h);

        int x0 = 28;
        int y = 22;
        g.setFont(Tema.fonte(Font.BOLD, 18));
        g.setColor(Tema.TINTA);
        y += g.getFontMetrics().getAscent();
        g.drawString(titulo, x0, y);

        g.setFont(Tema.fonte(Font.PLAIN, 13));
        g.setColor(Tema.TINTA_SECUNDARIA);
        for (String linha : subtitulo.split("\n")) {
            y += 20;
            g.drawString(linha, x0, y);
        }

        List<ItemLegenda> itens = legenda();
        if (itens.size() >= 2) {
            y += 14;
            y = desenharLegenda(g, itens, x0, y, w - x0 - 28);
        }
        Rectangle area = new Rectangle(x0, y + 18, w - x0 - 28, h - (y + 18) - 18);
        desenharPlot(g, area);
    }

    private int desenharLegenda(Graphics2D g, List<ItemLegenda> itens, int x0, int y, int largura) {
        g.setFont(Tema.fonte(Font.PLAIN, 13));
        FontMetrics fm = g.getFontMetrics();
        int x = x0;
        int linhaY = y + fm.getAscent();
        for (ItemLegenda it : itens) {
            int larguraItem = 22 + fm.stringWidth(it.nome()) + 22;
            if (x > x0 && x + larguraItem > x0 + largura) {
                x = x0;
                linhaY += 22;
            }
            int cy = linhaY - fm.getAscent() / 2 + 1;
            if (it.linha()) {
                g.setColor(it.cor());
                g.setStroke(Tema.LINHA_SERIE);
                g.draw(new Line2D.Double(x, cy, x + 16, cy));
                marcador(g, x + 8, cy, it.cor());
            } else {
                g.setColor(it.cor());
                g.fill(new RoundRectangle2D.Double(x + 2, cy - 6, 12, 12, 4, 4));
            }
            g.setColor(Tema.TINTA_SECUNDARIA);
            g.drawString(it.nome(), x + 22, linhaY);
            x += larguraItem;
        }
        return linhaY + fm.getDescent();
    }

    // ---- utilidades para as subclasses ----

    /** Registra uma área com dica de mouse (área mínima de 24×24 px). */
    void alvo(Shape s, String dicaHtml) {
        Rectangle2D r = s.getBounds2D();
        double w = Math.max(24, r.getWidth());
        double h = Math.max(24, r.getHeight());
        alvos.add(new Alvo(new Rectangle2D.Double(r.getCenterX() - w / 2, r.getCenterY() - h / 2, w, h), dicaHtml));
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        Alvo melhor = null;
        double melhorDist = Double.MAX_VALUE;
        for (Alvo a : alvos) {
            if (a.area().contains(e.getPoint())) {
                double d = e.getPoint().distance(a.area().getCenterX(), a.area().getCenterY());
                if (d < melhorDist) {
                    melhorDist = d;
                    melhor = a;
                }
            }
        }
        return melhor == null ? null : "<html>" + melhor.dica() + "</html>";
    }

    /** Marcador de ponto: anel de 2 px na cor da superfície + disco de raio 4 px. */
    static void marcador(Graphics2D g, double x, double y, Color cor) {
        g.setColor(Tema.SUPERFICIE);
        g.fill(new Ellipse2D.Double(x - 6, y - 6, 12, 12));
        g.setColor(cor);
        g.fill(new Ellipse2D.Double(x - 4, y - 4, 8, 8));
    }

    /** Linhas de grade horizontais e rótulos do eixo Y. Devolve a largura usada pelos rótulos. */
    static void eixoY(Graphics2D g, Eixo eixo, Rectangle plot, String titulo) {
        g.setFont(Tema.fonte(Font.PLAIN, 12));
        FontMetrics fm = g.getFontMetrics();
        g.setStroke(Tema.LINHA_FINA);
        for (double v : eixo.marcas()) {
            double y = eixo.mapear(v, plot.getMaxY(), plot.getMinY());
            g.setColor(Tema.GRADE);
            g.draw(new Line2D.Double(plot.getMinX(), y, plot.getMaxX(), y));
            String s = eixo.rotulo(v);
            g.setColor(Tema.TINTA_SECUNDARIA);
            g.drawString(s, (float) (plot.getMinX() - 8 - fm.stringWidth(s)), (float) (y + fm.getAscent() / 2.0 - 2));
        }
        // título do eixo, girado
        AffineTransform t = g.getTransform();
        g.setFont(Tema.fonte(Font.PLAIN, 12));
        g.translate(plot.getMinX() - 58, plot.getCenterY());
        g.rotate(-Math.PI / 2);
        g.setColor(Tema.TINTA_SECUNDARIA);
        g.drawString(titulo, -g.getFontMetrics().stringWidth(titulo) / 2f, 0);
        g.setTransform(t);
    }

    /** Linha de base/eixo X. */
    static void linhaBase(Graphics2D g, Rectangle plot) {
        g.setColor(Tema.EIXO);
        g.setStroke(Tema.LINHA_FINA);
        g.draw(new Line2D.Double(plot.getMinX(), plot.getMaxY(), plot.getMaxX(), plot.getMaxY()));
    }

    static void textoCentrado(Graphics2D g, String s, double cx, double baseline) {
        g.drawString(s, (float) (cx - g.getFontMetrics().stringWidth(s) / 2.0), (float) baseline);
    }
}
