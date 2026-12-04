package paralela.graficos;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Gráfico de linhas com marcadores, barras de incerteza opcionais (IC 95%), uma linha de
 * referência opcional (ex.: speedup ideal) e rótulos diretos no fim de cada linha quando
 * não colidem (a legenda continua sempre presente).
 */
final class GraficoLinhas extends Grafico {

    record Ponto(double x, double y, double yInf, double ySup, String dica) {
        Ponto(double x, double y, String dica) {
            this(x, y, Double.NaN, Double.NaN, dica);
        }
    }

    record Serie(String nome, Color cor, List<Ponto> pontos) {
    }

    /** Linha de referência cinza (não é uma série de dados), ex.: y = x. */
    record Referencia(String nome, List<Ponto> pontos) {
    }

    private final List<Serie> series;
    private final Referencia referencia;
    private final String tituloX;
    private final String tituloY;
    private final boolean logX;
    private final boolean logY;
    private final List<Double> marcasX;

    GraficoLinhas(String id, String titulo, String subtitulo, String tituloX, String tituloY,
                  boolean logX, boolean logY, List<Double> marcasX, List<Serie> series, Referencia referencia) {
        super(id, titulo, subtitulo, 1200, 680);
        this.series = series;
        this.referencia = referencia;
        this.tituloX = tituloX;
        this.tituloY = tituloY;
        this.logX = logX;
        this.logY = logY;
        this.marcasX = marcasX;
    }

    @Override
    List<ItemLegenda> legenda() {
        List<ItemLegenda> l = new ArrayList<>();
        for (Serie s : series) {
            l.add(new ItemLegenda(s.nome(), s.cor(), true));
        }
        return l;
    }

    @Override
    void desenharPlot(Graphics2D g, Rectangle area) {
        double xMin = Double.MAX_VALUE, xMax = -Double.MAX_VALUE, yMin = Double.MAX_VALUE, yMax = -Double.MAX_VALUE;
        List<Ponto> todos = new ArrayList<>();
        series.forEach(s -> todos.addAll(s.pontos()));
        if (referencia != null) {
            todos.addAll(referencia.pontos());
        }
        for (Ponto p : todos) {
            xMin = Math.min(xMin, p.x());
            xMax = Math.max(xMax, p.x());
            yMin = Math.min(yMin, Double.isNaN(p.yInf()) ? p.y() : Math.min(p.y(), p.yInf()));
            yMax = Math.max(yMax, Double.isNaN(p.ySup()) ? p.y() : Math.max(p.y(), p.ySup()));
        }
        if (todos.isEmpty()) {
            return;
        }
        Eixo ex = logX ? Eixo.log(xMin, xMax)
                : marcasX != null ? Eixo.linearComMarcas(Math.min(0, xMin), xMax, marcasX) : Eixo.linear(xMin, xMax);
        Eixo ey = logY ? Eixo.log(Math.max(yMin, 1e-6), yMax) : Eixo.linear(Math.min(0, yMin), yMax);

        // margem direita para rótulos diretos no fim das linhas
        g.setFont(Tema.fonte(Font.PLAIN, 12));
        FontMetrics fm = g.getFontMetrics();
        int maiorNome = series.stream().mapToInt(s -> fm.stringWidth(s.nome())).max().orElse(0);
        int direita = Math.min(260, maiorNome + 20);
        Rectangle plot = new Rectangle(area.x + 70, area.y + 6, area.width - 70 - direita, area.height - 6 - 50);

        eixoY(g, ey, plot, tituloY);
        linhaBase(g, plot);

        // marcas e título do eixo X
        g.setFont(Tema.fonte(Font.PLAIN, 12));
        g.setColor(Tema.TINTA_SECUNDARIA);
        for (double v : ex.marcas()) {
            double x = ex.mapear(v, plot.getMinX(), plot.getMaxX());
            g.setColor(Tema.EIXO);
            g.draw(new Line2D.Double(x, plot.getMaxY(), x, plot.getMaxY() + 4));
            g.setColor(Tema.TINTA_SECUNDARIA);
            textoCentrado(g, ex.rotulo(v), x, plot.getMaxY() + 18);
        }
        textoCentrado(g, tituloX, plot.getCenterX(), plot.getMaxY() + 42);

        // linha de referência
        if (referencia != null) {
            g.setColor(Tema.EIXO);
            g.setStroke(new java.awt.BasicStroke(1.5f));
            g.draw(caminho(referencia.pontos(), ex, ey, plot));
            Ponto ult = referencia.pontos().get(referencia.pontos().size() - 1);
            double ux = ex.mapear(ult.x(), plot.getMinX(), plot.getMaxX());
            double uy = ey.mapear(ult.y(), plot.getMaxY(), plot.getMinY());
            g.setColor(Tema.TINTA_SECUNDARIA);
            g.drawString(referencia.nome(), (float) ux + 8, (float) uy + 4);
        }

        // séries: incerteza, linha, marcadores
        for (Serie s : series) {
            g.setStroke(Tema.LINHA_FINA);
            g.setColor(new Color(s.cor().getRed(), s.cor().getGreen(), s.cor().getBlue(), 150));
            for (Ponto p : s.pontos()) {
                if (!Double.isNaN(p.yInf()) && p.yInf() > 0) {
                    double x = ex.mapear(p.x(), plot.getMinX(), plot.getMaxX());
                    g.draw(new Line2D.Double(x, ey.mapear(p.yInf(), plot.getMaxY(), plot.getMinY()),
                            x, ey.mapear(p.ySup(), plot.getMaxY(), plot.getMinY())));
                }
            }
            g.setStroke(Tema.LINHA_SERIE);
            g.setColor(s.cor());
            g.draw(caminho(s.pontos(), ex, ey, plot));
        }
        for (Serie s : series) {
            for (Ponto p : s.pontos()) {
                double x = ex.mapear(p.x(), plot.getMinX(), plot.getMaxX());
                double y = ey.mapear(p.y(), plot.getMaxY(), plot.getMinY());
                marcador(g, x, y, s.cor());
                alvo(new Rectangle2D.Double(x - 6, y - 6, 12, 12), p.dica());
            }
        }

        rotulosDiretos(g, ex, ey, plot);
    }

    /** Nome da série no fim da linha, só quando não colide com outro rótulo. */
    private void rotulosDiretos(Graphics2D g, Eixo ex, Eixo ey, Rectangle plot) {
        record Rotulo(String texto, double x, double y) {
        }
        List<Rotulo> rotulos = new ArrayList<>();
        for (Serie s : series) {
            if (s.pontos().isEmpty()) {
                continue;
            }
            Ponto ult = s.pontos().get(s.pontos().size() - 1);
            rotulos.add(new Rotulo(s.nome(), ex.mapear(ult.x(), plot.getMinX(), plot.getMaxX()) + 10,
                    ey.mapear(ult.y(), plot.getMaxY(), plot.getMinY())));
        }
        rotulos.sort(Comparator.comparingDouble(Rotulo::y));
        g.setFont(Tema.fonte(Font.PLAIN, 12));
        g.setColor(Tema.TINTA);
        for (int i = 0; i < rotulos.size(); i++) {
            boolean colideAntes = i > 0 && rotulos.get(i).y() - rotulos.get(i - 1).y() < 15;
            boolean colideDepois = i + 1 < rotulos.size() && rotulos.get(i + 1).y() - rotulos.get(i).y() < 15;
            if (!colideAntes && !colideDepois) {
                Rotulo r = rotulos.get(i);
                g.drawString(r.texto(), (float) r.x(), (float) r.y() + 4);
            }
        }
    }

    private static Path2D caminho(List<Ponto> pontos, Eixo ex, Eixo ey, Rectangle plot) {
        Path2D.Double p = new Path2D.Double();
        boolean primeiro = true;
        for (Ponto pt : pontos) {
            double x = ex.mapear(pt.x(), plot.getMinX(), plot.getMaxX());
            double y = ey.mapear(pt.y(), plot.getMaxY(), plot.getMinY());
            if (primeiro) {
                p.moveTo(x, y);
                primeiro = false;
            } else {
                p.lineTo(x, y);
            }
        }
        return p;
    }
}
