package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 서버 폴더 PDF 저장소의 단위 테스트. 저장 폴더 밖의 파일은 읽지 못해야 한다.
 */
class LocalFolderPdfStorageTest {

    @TempDir
    Path root;

    @Test
    @DisplayName("UT-BE-HEALTH-020 저장 폴더 안의 PDF는 읽는다")
    void readsFileInsideStorageDir() throws IOException {
        Files.writeString(root.resolve("a.pdf"), "가짜");

        assertThat(new LocalFolderPdfStorage(root.toString()).load("a.pdf").exists()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-021 저장 폴더 밖을 가리키는 위치(..)는 읽지 않고 실패한다")
    void rejectsPathOutsideStorageDir() throws IOException {
        Path storage = Files.createDirectory(root.resolve("storage"));
        Files.writeString(root.resolve("secret.txt"), "가짜 비밀");

        assertThatThrownBy(() -> new LocalFolderPdfStorage(storage.toString()).load("../secret.txt"))
                .isInstanceOf(PdfStorageException.class);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-022 폴더 설정이 비어 있거나 파일이 없으면 실패한다")
    void failsWhenNotConfiguredOrMissing() {
        assertThatThrownBy(() -> new LocalFolderPdfStorage("").load("a.pdf"))
                .isInstanceOf(PdfStorageException.class);
        assertThatThrownBy(() -> new LocalFolderPdfStorage(root.toString()).load("missing.pdf"))
                .isInstanceOf(PdfStorageException.class);
    }
}
