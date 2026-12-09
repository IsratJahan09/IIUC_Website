package com.iiuc.ums.shared.storage;

import com.iiuc.ums.shared.config.AppProperties;
import com.iiuc.ums.shared.exception.BusinessException;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stores uploads outside the web root under random names.
 * <ul>
 *   <li>Allowed types are checked by extension AND by the file's first bytes (magic numbers).</li>
 *   <li>The user's filename is never used as a path, only (cleaned) as the download name.</li>
 *   <li>Files are only served by controllers that check who may see them.</li>
 * </ul>
 */
@Service
public class FileStorageService {

    public enum Category {
        PHOTO(2 * 1024 * 1024, Set.of("jpg", "jpeg", "png")),
        DOCUMENT(10 * 1024 * 1024, Set.of("pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "txt", "zip", "jpg", "jpeg", "png"));

        final long maxBytes;
        final Set<String> extensions;

        Category(long maxBytes, Set<String> extensions) {
            this.maxBytes = maxBytes;
            this.extensions = extensions;
        }

        public long maxBytes() {
            return maxBytes;
        }

        public Set<String> extensions() {
            return extensions;
        }
    }

    private static final Map<String, String> CONTENT_TYPES = Map.ofEntries(
            Map.entry("pdf", "application/pdf"), Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("txt", "text/plain"), Map.entry("zip", "application/zip"),
            Map.entry("jpg", "image/jpeg"), Map.entry("jpeg", "image/jpeg"), Map.entry("png", "image/png"));

    private final Path root;

    public FileStorageService(AppProperties properties) {
        this.root = Path.of(properties.storage().uploadDir()).toAbsolutePath().normalize();
    }

    public StoredFile store(MultipartFile file, Category category) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Please choose a file.");
        }
        if (file.getSize() > category.maxBytes) {
            throw new BusinessException("The file is too large (maximum " + (category.maxBytes / (1024 * 1024)) + " MB).");
        }
        String original = cleanName(file.getOriginalFilename());
        String ext = extension(original);
        if (!category.extensions.contains(ext)) {
            throw new BusinessException("This file type is not allowed. Allowed: " + String.join(", ", category.extensions) + ".");
        }
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(8);
            if (!signatureMatches(ext, head)) {
                throw new BusinessException("The file content does not match its type.");
            }
        } catch (IOException ex) {
            throw new BusinessException("The file could not be read.");
        }
        LocalDate today = LocalDate.now();
        String relative = category.name().toLowerCase(Locale.ROOT) + "/" + today.getYear() + "/"
                + String.format("%02d", today.getMonthValue()) + "/" + UUID.randomUUID() + "." + ext;
        Path target = resolve(relative);
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(target.getParent());
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new BusinessException("The file could not be saved. Please try again.");
        }
        return new StoredFile(relative, original, CONTENT_TYPES.get(ext));
    }

    public Resource load(String relativePath) {
        try {
            Resource resource = new UrlResource(resolve(relativePath).toUri());
            if (!resource.exists()) {
                throw new com.iiuc.ums.shared.exception.ResourceNotFoundException("File not found");
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new com.iiuc.ums.shared.exception.ResourceNotFoundException("File not found");
        }
    }

    public void delete(String relativePath) {
        if (relativePath == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(relativePath));
        } catch (IOException ignored) {
            // leftover file is harmless; nothing links to it any more
        }
    }

    /** Resolves inside the upload folder only (blocks ../ path traversal). */
    Path resolve(String relativePath) {
        Path p = root.resolve(relativePath).normalize();
        if (!p.startsWith(root)) {
            throw new BusinessException("Invalid file path.");
        }
        return p;
    }

    static String cleanName(String name) {
        if (name == null || name.isBlank()) {
            return "file";
        }
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[^A-Za-z0-9._ -]", "_");
        return base.length() > 120 ? base.substring(base.length() - 120) : base;
    }

    static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** Checks the first bytes of the file against the expected format. */
    static boolean signatureMatches(String ext, byte[] h) {
        return switch (ext) {
            case "png" -> h.length >= 4 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
            case "jpg", "jpeg" -> h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
            case "pdf" -> h.length >= 4 && h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F';
            case "docx", "pptx", "xlsx", "zip" -> h.length >= 2 && h[0] == 'P' && h[1] == 'K';
            case "doc", "ppt", "xls" -> h.length >= 4 && (h[0] & 0xFF) == 0xD0 && (h[1] & 0xFF) == 0xCF
                    && (h[2] & 0xFF) == 0x11 && (h[3] & 0xFF) == 0xE0;
            case "txt" -> true;
            default -> false;
        };
    }
}
