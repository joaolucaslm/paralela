package paralela.graficos;

import java.awt.BorderLayout;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;

/** Janela Swing com um gráfico por aba e uma aba com a tabela completa do resumo. */
public final class GraficosApp {

    private GraficosApp() {
    }

    public static void abrir(Path resumo) throws IOException {
        Dados dados = Dados.ler(resumo);
        List<Grafico> graficos = Graficos.criar(dados);
        SwingUtilities.invokeLater(() -> {
            JFrame janela = new JFrame("Contagem de palavras — SerialCPU × ParallelCPU × ParallelGPU");
            JTabbedPane abas = new JTabbedPane();
            for (Grafico g : graficos) {
                JScrollPane rolagem = new JScrollPane(g);
                rolagem.setBorder(BorderFactory.createEmptyBorder());
                abas.addTab(Graficos.nomeAba(g), rolagem);
            }
            abas.addTab("Tabela", tabela(dados, resumo));
            janela.add(abas);
            janela.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            janela.setSize(1260, 800);
            janela.setLocationRelativeTo(null);
            janela.setVisible(true);
        });
    }

    /** Visão em tabela (equivalente acessível dos gráficos), ordenável por coluna. */
    private static JPanel tabela(Dados dados, Path resumo) {
        String[] colunas = {"Arquivo", "MB", "Palavra", "Ocorrências", "Configuração", "n", "Média (ms)",
            "Desvio (ms)", "CV (%)", "IC95% inf (ms)", "IC95% sup (ms)", "Speedup", "Eficiência", "Kernel GPU (ms)",
            "Cópia GPU (ms)"};
        List<Dados.Linha> linhas = dados.linhas;
        AbstractTableModel modelo = new AbstractTableModel() {
            @Override
            public int getRowCount() {
                return linhas.size();
            }

            @Override
            public int getColumnCount() {
                return colunas.length;
            }

            @Override
            public String getColumnName(int c) {
                return colunas[c];
            }

            @Override
            public Class<?> getColumnClass(int c) {
                return switch (c) {
                    case 0, 2, 4 -> String.class;
                    case 3, 5 -> Long.class;
                    default -> Double.class;
                };
            }

            @Override
            public Object getValueAt(int r, int c) {
                Dados.Linha x = linhas.get(r);
                return switch (c) {
                    case 0 -> x.arquivo();
                    case 1 -> arred(x.tamanhoMb(), 2);
                    case 2 -> x.palavra();
                    case 3 -> x.ocorrencias();
                    case 4 -> x.rotulo();
                    case 5 -> (long) x.n();
                    case 6 -> arred(x.media(), 3);
                    case 7 -> arred(x.desvio(), 3);
                    case 8 -> arred(x.cv(), 1);
                    case 9 -> arred(x.ic95Inf(), 3);
                    case 10 -> arred(x.ic95Sup(), 3);
                    case 11 -> arred(x.speedup(), 2);
                    case 12 -> arred(x.eficiencia(), 2);
                    case 13 -> arred(x.kernel(), 3);
                    default -> arred(x.transferencia(), 3);
                };
            }
        };
        JTable t = new JTable(modelo);
        t.setAutoCreateRowSorter(true);
        t.setFillsViewportHeight(true);
        t.getColumnModel().getColumn(4).setPreferredWidth(220);
        JPanel p = new JPanel(new BorderLayout());
        JLabel origem = new JLabel("Fonte: " + resumo.toAbsolutePath());
        origem.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        p.add(origem, BorderLayout.NORTH);
        p.add(new JScrollPane(t), BorderLayout.CENTER);
        return p;
    }

    private static Double arred(double v, int casas) {
        if (Double.isNaN(v)) {
            return null;
        }
        double f = Math.pow(10, casas);
        return Math.round(v * f) / f;
    }
}
