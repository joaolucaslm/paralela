package paralela.benchmark;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * CSV simples (RFC 4180): separador vírgula, decimal com ponto, UTF-8.
 * Fácil de abrir em planilhas, pandas, ou ler de volta em Java ({@link #ler(Path)}).
 */
public final class Csv implements Closeable {

    private final BufferedWriter saida;

    public Csv(Path arquivo, String... cabecalho) throws IOException {
        Path pasta = arquivo.toAbsolutePath().getParent();
        if (pasta != null) {
            Files.createDirectories(pasta);
        }
        this.saida = Files.newBufferedWriter(arquivo, StandardCharsets.UTF_8);
        linha((Object[]) cabecalho);
    }

    public void linha(Object... valores) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < valores.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(formatar(valores[i]));
        }
        saida.write(sb.toString());
        saida.newLine();
        saida.flush();
    }

    @Override
    public void close() throws IOException {
        saida.close();
    }

    private static String formatar(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof Double d) {
            return d.isNaN() || d.isInfinite() ? "" : String.format(Locale.ROOT, "%.4f", d);
        }
        String s = v.toString();
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }

    /** Lê um CSV com cabeçalho; cada linha vira um mapa coluna → valor (ordem preservada). */
    public static List<Map<String, String>> ler(Path arquivo) throws IOException {
        List<String> linhas = Files.readAllLines(arquivo, StandardCharsets.UTF_8);
        List<Map<String, String>> registros = new ArrayList<>();
        if (linhas.isEmpty()) {
            return registros;
        }
        List<String> cabecalho = dividir(linhas.get(0));
        for (int i = 1; i < linhas.size(); i++) {
            if (linhas.get(i).isBlank()) {
                continue;
            }
            List<String> campos = dividir(linhas.get(i));
            Map<String, String> r = new LinkedHashMap<>();
            for (int c = 0; c < cabecalho.size(); c++) {
                r.put(cabecalho.get(c), c < campos.size() ? campos.get(c) : "");
            }
            registros.add(r);
        }
        return registros;
    }

    private static List<String> dividir(String linha) {
        List<String> campos = new ArrayList<>();
        StringBuilder atual = new StringBuilder();
        boolean aspas = false;
        for (int i = 0; i < linha.length(); i++) {
            char c = linha.charAt(i);
            if (aspas) {
                if (c == '"' && i + 1 < linha.length() && linha.charAt(i + 1) == '"') {
                    atual.append('"');
                    i++;
                } else if (c == '"') {
                    aspas = false;
                } else {
                    atual.append(c);
                }
            } else if (c == '"') {
                aspas = true;
            } else if (c == ',') {
                campos.add(atual.toString());
                atual.setLength(0);
            } else {
                atual.append(c);
            }
        }
        campos.add(atual.toString());
        return campos;
    }
}
