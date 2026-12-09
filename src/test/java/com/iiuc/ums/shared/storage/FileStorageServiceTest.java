package com.iiuc.ums.shared.storage;

import com.iiuc.ums.shared.config.AppProperties;
import com.iiuc.ums.shared.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileStorageServiceTest {

    @TempDir
    Path dir;
    private FileStorageService storage;

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
    private static final byte[] PDF = "%PDF-1.7\n...".getBytes();

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties(null, null, null, null, null, null, null, null, null, null, null, null,
                null, new AppProperties.Storage(dir.toString()));
        storage = new FileStorageService(props);
    }

    @Test
    void storesUnderARandomNameAndKeepsTheOriginalNameForDownload() throws Exception {
        StoredFile stored = storage.store(new MockMultipartFile("file", "../../My Notes.pdf", "application/pdf", PDF),
                FileStorageService.Category.DOCUMENT);
        assertThat(stored.path()).startsWith("document/").endsWith(".pdf").doesNotContain("Notes");
        assertThat(stored.originalName()).isEqualTo("My Notes.pdf");
        assertThat(stored.contentType()).isEqualTo("application/pdf");
        assertThat(Files.exists(dir.resolve(stored.path()))).isTrue();
    }

    @Test
    void contentMustMatchTheExtension() {
        MockMultipartFile fakePdf = new MockMultipartFile("file", "virus.pdf", "application/pdf", "MZ\u0090\u0000".getBytes());
        assertThatThrownBy(() -> storage.store(fakePdf, FileStorageService.Category.DOCUMENT))
                .isInstanceOf(BusinessException.class).hasMessageContaining("does not match");
    }

    @Test
    void disallowedTypesAndOversizedPhotosAreRejected() {
        assertThatThrownBy(() -> storage.store(new MockMultipartFile("file", "page.html", "text/html", "<script>".getBytes()),
                FileStorageService.Category.DOCUMENT)).isInstanceOf(BusinessException.class);
        byte[] big = new byte[3 * 1024 * 1024];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        assertThatThrownBy(() -> storage.store(new MockMultipartFile("photo", "me.png", "image/png", big),
                FileStorageService.Category.PHOTO)).isInstanceOf(BusinessException.class).hasMessageContaining("too large");
        assertThat(storage.store(new MockMultipartFile("photo", "me.png", "image/png", PNG),
                FileStorageService.Category.PHOTO).path()).startsWith("photo/");
    }

    @Test
    void pathTraversalIsBlocked() {
        assertThatThrownBy(() -> storage.resolve("../../etc/passwd")).isInstanceOf(BusinessException.class);
    }
}
