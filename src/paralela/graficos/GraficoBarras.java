package paralela.graficos;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

/**
 * Colunas agrupadas: uma coluna por série em cada categoria, crescendo de uma única linha de
 * base, com no máximo 24 px de largura e cantos arredondados só na ponta. Valor na ponta de
 * cada coluna, barras de incerteza opcionais e linha de referência opcional (ex.: speedup 1×).
 */
final class GraficoBarras extends Grafico {

    /** {@code erroInf}/{@code erroSup} podem ser nulos (sem barra de incerteza). */
    record Serie(String nome, Color cor, double[] valores, double[] erroInf, double[] erroSup, String[] dicas) {
    }

    private final List<String> categorias;
    private final List<Serie> series;
    private final String tituloY;
    private final Double referencia;
    private final String nomeReferencia;
    private final DoubleFunction<String> formato;

    GraficoBarras(String id, String titulo, String subtitulo, String tituloY, List<String> categorias,
                  List<Serie> series, Double referencia, String nomeReferencia, DoubleFunction<String> formato) {
        super(id, titulo, subtitulo, 1200, 680);
        this.categorias = categorias;
        this.series = series;
        this.tituloY = tituloY;
        this.referencia = referencia;
        this.nomeReferencia = nomeReferencia;
        this.formato = formato;
    }

    @Override
    List<ItemLegenda> legenda() {
        List<ItemLegenda> l = new ArrayList<>();
        for (Serie s : series) {
            l.add(new ItemLegenda(s.nome(), s.cor(), false));
        }
        return l;
    }

    @Override
    void desenharPlot(Graphics2D g, Rectangle area) {
        double max = referencia == null ? 0 : referencia;
        for (Serie s : series) {
            for (int i = 0; i < s.valores().length; i++) {
                if (!Double.isNaN(s.valores()[i])) {
                    max = Math.max(max, s.valores()[i]);
                }
                if (s.erroSup() != null && !Double.isNaN(s.erroSup()[i])) {
                    max = Math.max(max, s.erroSup()[i]);
                }
            }
        }
        Eixo ey = Eixo.linear(0, max * 1.08);
        Rectangle plot = new Rectangle(area.x + 70, area.y + 6, area.width - 70 - 110, area.height - 6 - 46);

        eixoY(g, ey, plot, tituloY);

        int nCat = categorias.size();
        int nSer = series.size();
        double banda = plot.getWidth() / nCat;
        double slot = Math.min(56, banda * 0.8 / nSer);
        double largura = Math.min(24, slot - 2);
        double base = plot.getMaxY();

        // rótulos das categorias (podem ter 2 linhas, separadas por \n)
        g.setFont(Tema.fonte(Font.PLAIN, 12));
        for (int c = 0; c < nCat; c++) {
            double cx = plot.getMinX() + banda * (c + 0.5);
            String[] linhas = categorias.get(c).split("\n");
            for (int k = 0; k < linhas.length; k++) {
                g.setColor(k == 0 ? Tema.TINTA : Tema.TINTA_SECUNDARIA);
                textoCentrado(g, linhas[k], cx, base + 20 + 16 * k);
            }
        }

        // colunas
        FontMetrics fmValor = g.getFontMetrics(Tema.fonte(Font.PLAIN, 11));
        for (int c = 0; c < nCat; c++) {
            double inicioGrupo = plot.getMinX() + banda * (c + 0.5) - slot * nSer / 2.0;
            for (int s = 0; s < nSer; s++) {
                Serie serie = series.get(s);
                double v = serie.valores()[c];
                if (Double.isNaN(v)) {
                    continue;
                }
                double x = inicioGrupo + slot * s + (slot - largura) / 2;
                double topo = ey.mapear(v, base, plot.getMinY());
                g.setColor(serie.cor());
                g.fill(coluna(x, topo, largura, base));
                alvo(new java.awt.geom.Rectangle2D.Double(x, topo, largura, base - topo), serie.dicas()[c]);

                double topoRotulo = topo;
                if (serie.erroInf() != null && !Double.isNaN(serie.erroInf()[c])) {
                    double y1 = ey.mapear(serie.erroInf()[c], base, plot.getMinY());
                    double y2 = ey.mapear(serie.erroSup()[c], base, plot.getMinY());
                    double cx = x + largura / 2;
                    g.setColor(Tema.TINTA_SECUNDARIA);
                    g.setStroke(Tema.LINHA_FINA);
                    g.draw(new Line2D.Double(cx, y1, cx, y2));
                    g.draw(new Line2D.Double(cx - 4, y2, cx + 4, y2));
                    g.draw(new Line2D.Double(cx - 4, y1, cx + 4, y1));
                    topoRotulo = Math.min(topo, y2);
                }
                String rotulo = formato.apply(v);
                if (fmValor.stringWidth(rotulo) <= slot + 6) {
                    g.setFont(Tema.fonte(Font.PLAIN, 11));
                    g.setColor(Tema.TINTA);
                    textoCentrado(g, rotulo, x + largura / 2, topoRotulo - 5);
                }
            }
        }

        linhaBase(g, plot);

        if (referencia != null) {
            double y = ey.mapear(referencia, base, plot.getMinY());
            g.setColor(Tema.TINTA_SECUNDARIA);
            g.setStroke(Tema.LINHA_FINA);
            g.draw(new Line2D.Double(plot.getMinX(), y, plot.getMaxX(), y));
            g.setFont(Tema.fonte(Font.PLAIN, 12));
            g.drawString(nomeReferencia, (float) plot.getMaxX() + 8, (float) y + 4);
        }
    }

    /** Coluna com 4 px de raio na ponta e quadrada na linha de base. */
    private static Path2D coluna(double x, double topo, double w, double base) {
        double r = Math.min(4, Math.max(0, (base - topo) / 2));
        Path2D.Double p = new Path2D.Double();
        p.moveTo(x, base);
        p.lineTo(x, topo + r);
        p.quadTo(x, topo, x + r, topo);
        p.lineTo(x + w - r, topo);
        p.quadTo(x + w, topo, x + w, topo + r);
        p.lineTo(x + w, base);
        p.closePath();
        return p;
    }
}
