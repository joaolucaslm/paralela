package paralela.graficos;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Barras horizontais 100% empilhadas: cada linha mostra a fração do total gasta em cada
 * componente. Segmentos separados por 2 px de superfície; percentual dentro do segmento
 * apenas quando cabe.
 */
final class GraficoEmpilhado extends Grafico {

    /** {@code valores} em unidades absolutas (ms); o gráfico mostra a fração de cada um. */
    record Linha(String rotulo, String subrotulo, double[] valores) {
    }

    private static final int ALTURA_LINHA = 40;
    private static final int ESPESSURA = 22;

    private final String[] componentes;
    private final Color[] cores;
    private final List<Linha> linhas;

    GraficoEmpilhado(String id, String titulo, String subtitulo, String[] componentes, Color[] cores, List<Linha> linhas) {
        super(id, titulo, subtitulo, 1200, 210 + ALTURA_LINHA * linhas.size());
        this.componentes = componentes;
        this.cores = cores;
        this.linhas = linhas;
    }

    @Override
    List<ItemLegenda> legenda() {
        List<ItemLegenda> l = new ArrayList<>();
        for (int i = 0; i < componentes.length; i++) {
            l.add(new ItemLegenda(componentes[i], cores[i], false));
        }
        return l;
    }

    @Override
    void desenharPlot(Graphics2D g, Rectangle area) {
        g.setFont(Tema.fonte(Font.PLAIN, 12));
        FontMetrics fm = g.getFontMetrics();
        int colunaRotulos = 0;
        for (Linha l : linhas) {
            colunaRotulos = Math.max(colunaRotulos, Math.max(fm.stringWidth(l.rotulo()), fm.stringWidth(l.subrotulo())));
        }
        colunaRotulos += 16;
        Rectangle plot = new Rectangle(area.x + colunaRotulos, area.y + 4, area.width - colunaRotulos - 20,
                ALTURA_LINHA * linhas.size());

        // grade vertical em 0, 25, 50, 75, 100 %
        for (int p = 0; p <= 100; p += 25) {
            double x = plot.getMinX() + plot.getWidth() * p / 100.0;
            g.setColor(p == 0 ? Tema.EIXO : Tema.GRADE);
            g.setStroke(Tema.LINHA_FINA);
            g.draw(new Line2D.Double(x, plot.getMinY(), x, plot.getMaxY()));
            g.setColor(Tema.TINTA_SECUNDARIA);
            textoCentrado(g, p + "%", x, plot.getMaxY() + 18);
        }
        textoCentrado(g, "Fração do tempo total de uma contagem na GPU", plot.getCenterX(), plot.getMaxY() + 40);

        FontMetrics fmSeg = g.getFontMetrics(Tema.fonte(Font.BOLD, 11));
        for (int i = 0; i < linhas.size(); i++) {
            Linha l = linhas.get(i);
            double cy = plot.getMinY() + ALTURA_LINHA * (i + 0.5);
            g.setFont(Tema.fonte(Font.PLAIN, 12));
            g.setColor(Tema.TINTA);
            g.drawString(l.rotulo(), area.x, (float) cy - 2);
            g.setColor(Tema.TINTA_SECUNDARIA);
            g.drawString(l.subrotulo(), area.x, (float) cy + 13);

            double total = 0;
            for (double v : l.valores()) {
                total += Math.max(0, v);
            }
            if (total <= 0) {
                continue;
            }
            int ultimo = -1;
            for (int k = 0; k < l.valores().length; k++) {
                if (l.valores()[k] > 0) {
                    ultimo = k;
                }
            }
            double x = plot.getMinX();
            for (int k = 0; k < l.valores().length; k++) {
                double v = Math.max(0, l.valores()[k]);
                if (v == 0) {
                    continue;
                }
                double w = plot.getWidth() * v / total;
                double wDesenho = k == ultimo ? w : Math.max(0, w - 2); // 2 px de superfície entre segmentos
                Shape seg = segmento(x, cy - ESPESSURA / 2.0, wDesenho, ESPESSURA, k == ultimo);
                g.setColor(cores[k]);
                g.fill(seg);
                double pct = 100 * v / total;
                alvo(new Rectangle2D.Double(x, cy - ESPESSURA / 2.0, Math.max(w, 1), ESPESSURA),
                        "<b>" + l.rotulo() + " — " + l.subrotulo() + "</b><br>" + componentes[k] + ": "
                                + Tema.ms(v) + " (" + Tema.num(pct, 1) + "%)<br>Total: " + Tema.ms(total));
                String txt = Tema.num(pct, 0) + "%";
                if (fmSeg.stringWidth(txt) + 12 <= wDesenho) {
                    g.setFont(Tema.fonte(Font.BOLD, 11));
                    g.setColor(Tema.textoSobre(cores[k]));
                    g.drawString(txt, (float) (x + 6), (float) (cy + fmSeg.getAscent() / 2.0 - 2));
                }
                x += w;
            }
        }
    }

    /** Segmento retangular; o último tem 4 px de raio na ponta direita. */
    private static Shape segmento(double x, double y, double w, double h, boolean ponta) {
        if (!ponta) {
            return new Rectangle2D.Double(x, y, w, h);
        }
        double r = Math.min(4, w / 2);
        Path2D.Double p = new Path2D.Double();
        p.moveTo(x, y);
        p.lineTo(x + w - r, y);
        p.quadTo(x + w, y, x + w, y + r);
        p.lineTo(x + w, y + h - r);
        p.quadTo(x + w, y + h, x + w - r, y + h);
        p.lineTo(x, y + h);
        p.closePath();
        return p;
    }
}
