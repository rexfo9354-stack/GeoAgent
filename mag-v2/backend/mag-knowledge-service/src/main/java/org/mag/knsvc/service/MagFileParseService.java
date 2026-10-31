package org.mag.knsvc.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * 文件解析服务：Tika 提取文本内容（PDF / DOCX / TXT / MD）。
 * 阶段3 新增，支持 multipart 文件上传。
 */
@Slf4j
@Service
public class MagFileParseService {

    private final Tika tika = new Tika();

    /**
     * 从上传文件中提取纯文本。
     */
    public String extractText(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("文件不能为空");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || filename.isBlank()) {
            throw new ServiceException("文件名不能为空");
        }
        // 大小限制：50MB
        if (file.getSize() > 50 * 1024 * 1024) {
            throw new ServiceException("文件超过 50MB 上限");
        }

        try (InputStream is = file.getInputStream()) {
            String text = tika.parseToString(is);
            if (text == null || text.isBlank()) {
                throw new ServiceException("文件解析结果为空（可能是图片或加密文档）");
            }
            log.info("file parsed: name={} size={} textLen={}", filename, file.getSize(), text.length());
            return text.trim();
        } catch (IOException | TikaException e) {
            log.warn("file parse fail: name={} error={}", filename, e.getMessage());
            throw new ServiceException("文件解析失败: " + e.getMessage());
        }
    }

    /**
     * 根据文件名推断 docType。
     */
    public String detectDocType(String filename) {
        if (filename == null) {
            return "text";
        }
        String lower = filename.toLowerCase();
        if (lower.endsWith(".pdf")) {
            return "pdf";
        }
        if (lower.endsWith(".docx") || lower.endsWith(".doc")) {
            return "docx";
        }
        if (lower.endsWith(".md") || lower.endsWith(".markdown")) {
            return "md";
        }
        if (lower.endsWith(".html") || lower.endsWith(".htm")) {
            return "html";
        }
        if (lower.endsWith(".csv") || lower.endsWith(".tsv")) {
            return "table";
        }
        if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
            return "table";
        }
        return "text";
    }
}

