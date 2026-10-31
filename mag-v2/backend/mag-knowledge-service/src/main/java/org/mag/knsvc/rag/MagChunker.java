package org.mag.knsvc.rag;

import lombok.RequiredArgsConstructor;
import org.mag.knsvc.config.MagKnowledgeProps;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 分块策略：
 * - sentence：原句读贪心合并
 * - semantic：按 Markdown 标题/空行分段后再合并
 * - parent_child：大窗父块 + 小窗子块（检索打 leaf，返回可扩展父正文）
 * 表格由 {@link MagTableExtractor} 先行抽出为 kind=table。
 */
@Component
@RequiredArgsConstructor
public class MagChunker {

    private final MagKnowledgeProps props;
    private final MagTableExtractor tableExtractor;

    /** 兼容旧调用：按配置默认策略，仅返回 leaf 文本列表 */
    public List<String> chunk(String text) {
        return chunkPieces(text, props.getChunk().getStrategy()).stream()
            .filter(p -> "leaf".equals(p.level()))
            .map(MagChunkPiece::content)
            .toList();
    }

    public List<MagChunkPiece> chunkPieces(String text, String strategy) {
        String s = strategy == null || strategy.isBlank()
            ? props.getChunk().getStrategy() : strategy.trim().toLowerCase();
        MagTableExtractor.Extracted ex = tableExtractor.extract(text);
        List<MagChunkPiece> out = new ArrayList<>();
        switch (s) {
            case "semantic" -> out.addAll(semantic(ex.textWithoutTables()));
            case "parent_child", "parent-child" -> out.addAll(parentChild(ex.textWithoutTables()));
            default -> out.addAll(sentenceLeaves(ex.textWithoutTables(), null));
        }
        for (String table : ex.tables()) {
            out.add(MagChunkPiece.leaf(table, "table", null));
        }
        return out;
    }

    private List<MagChunkPiece> sentenceLeaves(String text, Integer parentSeq) {
        List<MagChunkPiece> out = new ArrayList<>();
        for (String c : greedyMerge(text, props.getChunk().getMaxChars(), props.getChunk().getOverlapChars())) {
            out.add(MagChunkPiece.leaf(c, "text", parentSeq));
        }
        return out;
    }

    private List<MagChunkPiece> semantic(String text) {
        List<MagChunkPiece> out = new ArrayList<>();
        for (String section : splitSemanticSections(text)) {
            String kind = section.startsWith("#") ? "heading" : "text";
            out.addAll(sentenceLeaves(section, null).stream()
                .map(p -> MagChunkPiece.leaf(p.content(), kind, null))
                .toList());
        }
        return out;
    }

    private List<MagChunkPiece> parentChild(String text) {
        int parentMax = Math.max(props.getChunk().getParentMaxChars(), props.getChunk().getMaxChars() * 2);
        int childMax = Math.max(props.getChunk().getMaxChars(), 100);
        int overlap = Math.max(props.getChunk().getOverlapChars(), 0);
        List<MagChunkPiece> out = new ArrayList<>();
        List<String> parents = greedyMerge(text, parentMax, Math.min(overlap * 2, parentMax / 4));
        // seq 在入库时重排；此处 parentSeq 用临时下标，由 ingest 映射
        for (int pi = 0; pi < parents.size(); pi++) {
            String parent = parents.get(pi);
            out.add(MagChunkPiece.parent(parent, "text"));
            int parentRef = pi; // 占位：ingest 时按出现顺序映射真实 parent seq
            for (String child : greedyMerge(parent, childMax, overlap)) {
                out.add(MagChunkPiece.leaf(child, "text", parentRef));
            }
        }
        return out;
    }

    /** Markdown 标题或空行分段 */
    static List<String> splitSemanticSections(String text) {
        String normalized = text == null ? "" : text.replace("\r\n", "\n").trim();
        if (normalized.isEmpty()) return List.of();
        String[] lines = normalized.split("\n", -1);
        List<String> sections = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String line : lines) {
            boolean heading = line.startsWith("#");
            boolean blank = line.isBlank();
            if ((heading || blank) && !cur.isEmpty()) {
                sections.add(cur.toString().trim());
                cur = new StringBuilder();
            }
            if (!blank || !cur.isEmpty()) {
                cur.append(line).append('\n');
            }
        }
        if (!cur.toString().isBlank()) {
            sections.add(cur.toString().trim());
        }
        return sections.isEmpty() ? List.of(normalized) : sections;
    }

    static List<String> greedyMerge(String text, int maxChars, int overlap) {
        List<String> out = new ArrayList<>();
        String normalized = text == null ? "" : text.replace("\r\n", "\n").trim();
        if (normalized.isEmpty()) return out;
        maxChars = Math.max(maxChars, 100);
        overlap = Math.max(overlap, 0);
        List<String> units = splitUnits(normalized);
        StringBuilder cur = new StringBuilder();
        for (String u : units) {
            if (u.length() > maxChars) {
                if (!cur.isEmpty()) {
                    out.add(cur.toString().trim());
                    cur = new StringBuilder();
                }
                for (int i = 0; i < u.length(); i += maxChars) {
                    out.add(u.substring(i, Math.min(u.length(), i + maxChars)));
                }
                continue;
            }
            if (cur.length() + u.length() > maxChars && !cur.isEmpty()) {
                out.add(cur.toString().trim());
                String tail = cur.length() > overlap ? cur.substring(cur.length() - overlap) : cur.toString();
                cur = new StringBuilder(tail);
            }
            cur.append(u);
        }
        if (!cur.toString().isBlank()) {
            out.add(cur.toString().trim());
        }
        return out;
    }

    private static List<String> splitUnits(String text) {
        List<String> units = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            cur.append(c);
            if (c == '。' || c == '！' || c == '？' || c == '；' || c == '\n' || c == '.' || c == '!' || c == '?') {
                units.add(cur.toString());
                cur = new StringBuilder();
            }
        }
        if (!cur.isEmpty()) units.add(cur.toString());
        return units;
    }
}
