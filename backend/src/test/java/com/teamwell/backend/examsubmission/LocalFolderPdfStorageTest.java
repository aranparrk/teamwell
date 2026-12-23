package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamSource;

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

    @Test
    @DisplayName("UT-BE-EMP-024 저장하면 새 이름으로 쓰고, 지우면 없어지며, 없는 파일을 지워도 실패하지 않는다")
    void storesAndDeletes() throws IOException {
        LocalFolderPdfStorage storage = new LocalFolderPdfStorage(root.resolve("new-dir").toString());

        String first = storage.store(new ByteArrayResource("가짜".getBytes(StandardCharsets.UTF_8)));
        String second = storage.store(new ByteArrayResource("가짜".getBytes(StandardCharsets.UTF_8)));

        assertThat(first).isNotEqualTo(second);
        assertThat(storage.load(first).getContentAsString(StandardCharsets.UTF_8)).isEqualTo("가짜");

        storage.delete(first);
        storage.delete(first);
        assertThatThrownBy(() -> storage.load(first)).isInstanceOf(PdfStorageException.class);
        assertThat(storage.load(second).exists()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-EMP-025 쓰다가 실패하면 쓰다 만 파일을 남기지 않는다")
    void leavesNoPartialFile() throws IOException {
        InputStreamSource broken = () -> new SequenceInputStream(
                new ByteArrayInputStream("%PDF-".getBytes(StandardCharsets.US_ASCII)),
                new InputStream() {
                    @Override
                    public int read() throws IOException {
                        throw new IOException("읽기 실패(가짜)");
                    }
                });

        assertThatThrownBy(() -> new LocalFolderPdfStorage(root.toString()).store(broken))
                .isInstanceOf(PdfStorageException.class);
        assertThat(root).isEmptyDirectory();
    }

    @Test
    @DisplayName("UT-BE-EMP-026 저장 폴더 밖의 파일은 지우지 않는다")
    void doesNotDeleteOutsideStorageDir() throws IOException {
        Path storage = Files.createDirectory(root.resolve("storage"));
        Path secret = Files.writeString(root.resolve("secret.txt"), "가짜 비밀");

        assertThatThrownBy(() -> new LocalFolderPdfStorage(storage.toString()).delete("../secret.txt"))
                .isInstanceOf(PdfStorageException.class);
        assertThat(secret).exists();
    }
}
