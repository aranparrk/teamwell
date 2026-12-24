package com.teamwell.backend.examsubmission;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.InputStreamSource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * 서버 폴더에 PDF를 저장하고 읽는 임시 구현. 폴더는 환경변수 PDF_STORAGE_DIR(teamwell.pdf.storage-dir)로 정한다.
 * PDF 저장 위치가 팀에서 정해지면 다른 구현으로 바꾼다.
 */
@Component
public class LocalFolderPdfStorage implements PdfStorage {

    private final String storageDir;

    public LocalFolderPdfStorage(@Value("${teamwell.pdf.storage-dir:}") String storageDir) {
        this.storageDir = storageDir;
    }

    @Override
    public Resource load(String storageKey) {
        Path file = resolve(storageKey);
        if (!Files.isRegularFile(file) || !Files.isReadable(file)) {
            throw new PdfStorageException("PDF 파일을 읽을 수 없습니다.");
        }
        return new FileSystemResource(file);
    }

    @Override
    public String store(InputStreamSource pdf) {
        String storageKey = UUID.randomUUID() + ".pdf";
        Path file = resolve(storageKey);
        try (InputStream content = pdf.getInputStream()) {
            Files.createDirectories(file.getParent());
            Files.copy(content, file);
        } catch (IOException e) {
            PdfStorageException failure = new PdfStorageException("PDF 파일을 저장할 수 없습니다.", e);
            try {
                Files.deleteIfExists(file);
            } catch (IOException cleanupError) {
                failure.addSuppressed(cleanupError);
            }
            throw failure;
        }
        return storageKey;
    }

    @Override
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolve(storageKey));
        } catch (IOException e) {
            throw new PdfStorageException("PDF 파일을 지울 수 없습니다.", e);
        }
    }

    // 저장 위치를 실제 파일 경로로 바꾼다. 저장 폴더 밖을 가리키면 실패한다.
    private Path resolve(String storageKey) {
        if (storageDir == null || storageDir.isBlank()) {
            throw new PdfStorageException("PDF 저장 폴더(PDF_STORAGE_DIR)가 설정되지 않았습니다.");
        }
        Path base = Path.of(storageDir).toAbsolutePath().normalize();
        Path file;
        try {
            file = base.resolve(storageKey).normalize();
        } catch (InvalidPathException e) {
            throw new PdfStorageException("PDF 저장 위치 형식이 올바르지 않습니다.", e);
        }
        // "../" 등으로 저장 폴더 밖의 파일을 다루지 못하게 막는다.
        if (!file.startsWith(base)) {
            throw new PdfStorageException("PDF 저장 위치가 저장 폴더 밖을 가리킵니다.");
        }
        return file;
    }
}
