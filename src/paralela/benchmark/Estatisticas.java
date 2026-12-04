package paralela.benchmark;

import java.util.Arrays;

/**
 * Estatística descritiva de uma amostra de tempos.
 *
 * @param n       tamanho da amostra
 * @param media   média aritmética
 * @param desvio  desvio-padrão amostral (divisor n-1)
 * @param mediana mediana
 * @param min     mínimo
 * @param max     máximo
 */
public record Estatisticas(int n, double media, double desvio, double mediana, double min, double max) {

    /** Valores críticos t de Student bicaudais a 95% para 1..30 graus de liberdade. */
    private static final double[] T95 = {
        Double.NaN, 12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228,
        2.201, 2.179, 2.160, 2.145, 2.131, 2.120, 2.110, 2.101, 2.093, 2.086,
        2.080, 2.074, 2.069, 2.064, 2.060, 2.056, 2.052, 2.048, 2.045, 2.042
    };

    public static Estatisticas de(double[] valores) {
        int n = valores.length;
        if (n == 0) {
            return new Estatisticas(0, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        }
        double[] v = valores.clone();
        Arrays.sort(v);
        double soma = 0;
        for (double x : v) {
            soma += x;
        }
        double media = soma / n;
        double quad = 0;
        for (double x : v) {
            quad += (x - media) * (x - media);
        }
        double desvio = n > 1 ? Math.sqrt(quad / (n - 1)) : 0;
        double mediana = n % 2 == 1 ? v[n / 2] : (v[n / 2 - 1] + v[n / 2]) / 2;
        return new Estatisticas(n, media, desvio, mediana, v[0], v[n - 1]);
    }

    /** Coeficiente de variação em % (desvio / média). */
    public double cvPct() {
        return media == 0 ? Double.NaN : 100 * desvio / media;
    }

    /** Meia-largura do intervalo de confiança de 95% da média (t de Student). */
    public double margemIc95() {
        if (n < 2) {
            return Double.NaN;
        }
        int gl = n - 1;
        double t = gl < T95.length ? T95[gl] : 1.96;
        return t * desvio / Math.sqrt(n);
    }

    /** Média de um vetor ignorando NaN (NaN se todos forem NaN). */
    public static double mediaSemNaN(double[] valores) {
        double soma = 0;
        int n = 0;
        for (double x : valores) {
            if (!Double.isNaN(x)) {
                soma += x;
                n++;
            }
        }
        return n == 0 ? Double.NaN : soma / n;
    }
}
