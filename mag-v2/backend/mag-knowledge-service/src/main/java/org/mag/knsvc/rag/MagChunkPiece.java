package org.mag.knsvc.rag;

/**
 * 分块单元：支持父子层级与表格/标题类型。
 */
public record MagChunkPiece(
    String content,
    String level,   // parent | leaf
    String kind,    // text | table | heading
    Integer parentSeq // leaf 指向同文档 parent 的 seq；parent 为 null
) {
    public static MagChunkPiece parent(String content, String kind) {
        return new MagChunkPiece(content, "parent", kind == null ? "text" : kind, null);
    }

    public static MagChunkPiece leaf(String content, String kind, Integer parentSeq) {
        return new MagChunkPiece(content, "leaf", kind == null ? "text" : kind, parentSeq);
    }
}
