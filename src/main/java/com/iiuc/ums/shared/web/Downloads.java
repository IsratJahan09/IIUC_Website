package com.iiuc.ums.shared.web;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** Builds safe file-download responses (always "attachment", never rendered inline as HTML). */
public final class Downloads {

    private Downloads() {
    }

    public static ResponseEntity<Resource> attachment(Resource resource, String fileName, String contentType) {
        MediaType type;
        try {
            type = contentType == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(contentType);
        } catch (Exception ex) {
            type = MediaType.APPLICATION_OCTET_STREAM;
        }
        if (type.includes(MediaType.TEXT_HTML) || "image/svg+xml".equals(type.toString())) {
            type = MediaType.APPLICATION_OCTET_STREAM;
        }
        String safeName = fileName == null || fileName.isBlank() ? "download" : fileName.replaceAll("[\\r\\n\"]", "_");
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(safeName, StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(resource);
    }

    public static ResponseEntity<byte[]> excel(byte[] bytes, String fileName) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString())
                .body(bytes);
    }
}
