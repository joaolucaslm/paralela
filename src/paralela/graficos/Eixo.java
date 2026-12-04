package paralela.graficos;

import java.util.ArrayList;
import java.util.List;

/** Escala de um eixo (linear ou logarítmica) com marcas "redondas". */
final class Eixo {

    final double min;
    final double max;
    final boolean log;
    private final List<Double> marcas;

    private Eixo(double min, double max, boolean log, List<Double> marcas) {
        this.min = min;
        this.max = max;
        this.log = log;
        this.marcas = marcas;
    }

    /** Escala linear de {@code min} até um pouco acima de {@code max}, com ~5 marcas redondas. */
    static Eixo linear(double min, double max) {
        if (max <= min) {
            max = min + 1;
        }
        double passo = passoRedondo((max - min) / 5);
        double ini = Math.floor(min / passo) * passo;
        double fim = Math.ceil(max / passo) * passo;
        List<Double> m = new ArrayList<>();
        for (double v = ini; v <= fim + passo / 2; v += passo) {
            m.add(Math.abs(v) < passo / 1e6 ? 0 : v);
        }
        return new Eixo(ini, fim, false, m);
    }

    /** Escala linear com marcas exatamente nos valores dados (ex.: nº de threads). */
    static Eixo linearComMarcas(double min, double max, List<Double> marcas) {
        return new Eixo(min, max, false, marcas);
    }

    /**
     * Escala logarítmica com limites nos valores 1-2-5 mais próximos dos dados (sem sobra de
     * décadas vazias). Marcas em 1-2-5 se couberem até 3 décadas; senão só nas potências de 10.
     */
    static Eixo log(double min, double max) {
        double lo = Math.pow(10, Math.floor(Math.log10(min)));
        double hi = Math.pow(10, Math.ceil(Math.log10(max)));
        List<Double> candidatos = new ArrayList<>();
        for (double d = lo; d <= hi * 1.0001; d *= 10) {
            for (double k : new double[] {1, 2, 5}) {
                if (d * k <= hi * 1.0001) {
                    candidatos.add(d * k);
                }
            }
        }
        double novoMin = lo;
        double novoMax = hi;
        for (double v : candidatos) {
            if (v <= min * 1.0001) {
                novoMin = v;
            }
        }
        for (int i = candidatos.size() - 1; i >= 0; i--) {
            if (candidatos.get(i) >= max * 0.9999) {
                novoMax = candidatos.get(i);
            }
        }
        boolean poucasDecadas = Math.log10(novoMax / novoMin) <= 3.01;
        List<Double> m = new ArrayList<>();
        for (double v : candidatos) {
            boolean potencia = Math.abs(Math.log10(v) - Math.round(Math.log10(v))) < 1e-9;
            boolean nosLimites = v >= novoMin * 0.9999 && v <= novoMax * 1.0001;
            if (nosLimites && (poucasDecadas || potencia || v == novoMin || v == novoMax)) {
                m.add(v);
            }
        }
        return new Eixo(novoMin, novoMax, true, m);
    }

    List<Double> marcas() {
        return marcas;
    }

    /** Converte um valor na coordenada de tela entre {@code p0} (em min) e {@code p1} (em max). */
    double mapear(double v, double p0, double p1) {
        double t;
        if (log) {
            t = (Math.log10(v) - Math.log10(min)) / (Math.log10(max) - Math.log10(min));
        } else {
            t = (v - min) / (max - min);
        }
        return p0 + t * (p1 - p0);
    }

    String rotulo(double v) {
        if (Math.abs(v) >= 1000) {
            return Tema.num(v, 0);
        }
        if (Math.abs(v) >= 1 || v == 0) {
            return Tema.num(v, 1);
        }
        return Tema.num(v, 3);
    }

    private static double passoRedondo(double bruto) {
        double exp = Math.pow(10, Math.floor(Math.log10(bruto)));
        double f = bruto / exp;
        double n = f <= 1 ? 1 : f <= 2 ? 2 : f <= 2.5 ? 2.5 : f <= 5 ? 5 : 10;
        return n * exp;
    }
}
