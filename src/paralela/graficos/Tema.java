package paralela.graficos;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Cores, fontes e traços dos gráficos. Paleta categórica e rampa azul validadas para
 * daltonismo (ordem fixa dos slots; a cor acompanha a entidade em todos os gráficos).
 */
final class Tema {

    static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    static final Color SUPERFICIE = cor("#ffffff");
    static final Color TINTA = cor("#191919");
    static final Color TINTA_SECUNDARIA = cor("#666666");
    static final Color GRADE = cor("#e7e7e7");
    static final Color EIXO = cor("#c2c2c2");

    /** Slots categóricos em ordem fixa: azul, laranja, água, amarelo, magenta, verde, violeta, vermelho. */
    static final Color[] CATEGORICA = {
        cor("#257de0"), cor("#f47230"), cor("#00b894"), cor("#f2a600"),
        cor("#ee7fac"), cor("#008a17"), cor("#6a4ce2"), cor("#ec4647")
    };

    /** Rampa ordinal azul (passos 250 → 650), do mais claro ao mais escuro. */
    static final Color[] RAMPA_AZUL = {
        cor("#84b9f3"), cor("#519ced"), cor("#257de0"), cor("#1b64be"), cor("#0f4a96")
    };

    static final Stroke LINHA_FINA = new BasicStroke(1f);
    static final Stroke LINHA_SERIE = new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    private Tema() {
    }

    static Font fonte(int estilo, float tamanho) {
        return new Font("Segoe UI", estilo, 1).deriveFont(estilo, tamanho);
    }

    /** Texto dentro de um preenchimento colorido: branco, exceto quase-preto no amarelo. */
    static Color textoSobre(Color preenchimento) {
        return preenchimento.equals(CATEGORICA[3]) ? cor("#0b0b0b") : Color.WHITE;
    }

    static void configurar(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    /** Número em pt-BR com até {@code casas} casas decimais (zeros à direita removidos). */
    static String num(double v, int casas) {
        NumberFormat f = NumberFormat.getNumberInstance(PT_BR);
        f.setMaximumFractionDigits(casas);
        f.setMinimumFractionDigits(0);
        return f.format(v);
    }

    /** Número em pt-BR com exatamente {@code casas} casas decimais. */
    static String numFixo(double v, int casas) {
        NumberFormat f = NumberFormat.getNumberInstance(PT_BR);
        f.setMaximumFractionDigits(casas);
        f.setMinimumFractionDigits(casas);
        return f.format(v);
    }

    /** Tempo em ms com casas suficientes para valores pequenos. */
    static String ms(double v) {
        if (v < 1) {
            return numFixo(v, 3) + " ms";
        }
        if (v < 100) {
            return numFixo(v, 2) + " ms";
        }
        return numFixo(v, 1) + " ms";
    }

    private static Color cor(String hex) {
        return new Color(Integer.parseInt(hex.substring(1), 16));
    }
}
