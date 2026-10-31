package org.mag.knsvc.rag;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从正文中抽出 Markdown / 简易管道表格，作为独立 table 块；其余文本返回 cleaned。
 */
@Component
public class MagTableExtractor {

    private static final Pattern MD_TABLE = Pattern.compile(
        "(?m)(?:^\\|.*\\|\\s*$\\n)+", Pattern.MULTILINE);

    public record Extracted(String textWithoutTables, List<String> tables) {}

    public Extracted extract(String content) {
        if (content == null || content.isBlank()) {
            return new Extracted("", List.of());
        }
        List<String> tables = new ArrayList<>();
        Matcher m = MD_TABLE.matcher(content);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String block = m.group().trim();
            if (looksLikeTable(block)) {
                tables.add(normalizeTable(block));
                m.appendReplacement(sb, "\n\n");
            }
        }
        m.appendTail(sb);
        // CSV 风格：连续 ≥3 行且含逗号且列数稳定
        String rest = sb.toString();
        Extracted csv = extractCsvBlocks(rest);
        tables.addAll(csv.tables());
        return new Extracted(csv.textWithoutTables().trim(), tables);
    }

    private static boolean looksLikeTable(String block) {
        String[] lines = block.split("\n");
        if (lines.length < 2) return false;
        int pipes = 0;
        for (String line : lines) {
            if (line.contains("|")) pipes++;
        }
        return pipes >= 2;
    }

    private static String normalizeTable(String block) {
        return "[表格]\n" + block.trim();
    }

    private static Extracted extractCsvBlocks(String text) {
        String[] lines = text.split("\n", -1);
        List<String> tables = new ArrayList<>();
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < lines.length) {
            if (!lines[i].contains(",") || lines[i].isBlank()) {
                out.append(lines[i]).append('\n');
                i++;
                continue;
            }
            int cols = lines[i].split(",", -1).length;
            if (cols < 2) {
                out.append(lines[i]).append('\n');
                i++;
                continue;
            }
            int j = i;
            List<String> buf = new ArrayList<>();
            while (j < lines.length && lines[j].contains(",")
                && lines[j].split(",", -1).length == cols) {
                buf.add(lines[j]);
                j++;
            }
            if (buf.size() >= 3) {
                tables.add("[表格/CSV]\n" + String.join("\n", buf));
                out.append('\n');
                i = j;
            } else {
                out.append(lines[i]).append('\n');
                i++;
            }
        }
        return new Extracted(out.toString(), tables);
    }
}
