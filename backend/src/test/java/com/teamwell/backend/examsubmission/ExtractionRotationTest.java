package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamSource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 눕거나 뒤집힌 사진 결과지를 바로 세워 저장하는 테스트. MySQL이 필요하다.
 * <p>
 * 개발용 DB를 같이 쓰므로 이 테스트만 쓰는 검진 건(1906년)을 만들고 끝나면 그 행만 지운다.
 * 파일은 테스트마다 새 임시 폴더에 저장한다.
 */
@SpringBootTest
@ActiveProfiles("local")
class ExtractionRotationTest {

    private static final int TEST_EXAM_YEAR = 1906;
    private static final int MAX_BYTES = 10_485_760;

    @TempDir
    Path pdfDir;

    @Autowired
    private ExamSubmissionRepository submissionRepository;

    @Autowired
    private ExamSubmissionJudgmentRepository judgmentRepository;

    @Autowired
    private ExamResultItemRepository resultItemRepository;

    @Autowired
    private PhotoPdfConverter photoPdfConverter;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private final ExtractionClient extractionClient = mock(ExtractionClient.class);
    private PdfStorage storage;
    private long assignmentId;
    private long accountId;

    @BeforeEach
    void setUp() {
        cleanUp();
        storage = new LocalFolderPdfStorage(pdfDir.toString());
        Map<String, Object> account = jdbc.queryForMap("SELECT id, employee_id FROM accounts WHERE email = ?",
                ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        accountId = (Long) account.get("id");
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, ?, 'ADDITIONAL', 1)", account.get("employee_id"), TEST_EXAM_YEAR);
        assignmentId = jdbc.queryForObject("SELECT id FROM exam_assignments WHERE exam_year = ?", Long.class,
                TEST_EXAM_YEAR);
    }

    @AfterEach
    void cleanUp() {
        String mine = "(SELECT s.id FROM exam_submissions s JOIN exam_assignments a ON a.id = s.exam_assignment_id "
                + "WHERE a.exam_year = ?)";
        jdbc.update("DELETE FROM exam_result_items WHERE exam_submission_id IN " + mine, TEST_EXAM_YEAR);
        jdbc.update("DELETE FROM exam_submissions WHERE exam_assignment_id IN "
                + "(SELECT id FROM exam_assignments WHERE exam_year = ?)", TEST_EXAM_YEAR);
        jdbc.update("DELETE FROM exam_assignments WHERE exam_year = ?", TEST_EXAM_YEAR);
    }

    @ParameterizedTest(name = "UT-BE-HEALTH-210 [{index}] {0}")
    @EnumSource(value = ExtractionStatus.class, names = {"SUCCEEDED", "FAILED"})
    @DisplayName("UT-BE-HEALTH-210 우리가 만든 사진 PDF는 쪽 회전이 네 방향 모두 맞게 바뀌고 옛 파일이 지워진다")
    void rotatesPhotoPdf(ExtractionStatus status) throws IOException {
        byte[] original = photoPdf(4);
        String oldKey = store(original);
        long id = insertPending(oldKey, original.length);
        List<Integer> angles = List.of(0, 90, 180, 270);
        answer(status == ExtractionStatus.SUCCEEDED ? succeeded("mg/dL", angles)
                : new ExtractionResult(status, "UNREADABLE", null, null, List.of(), null, List.of(), angles));

        service(storage).process(List.of(id));

        ExamSubmission saved = submissionRepository.findById(id).orElseThrow();
        assertThat(saved.getExtractionStatus()).isEqualTo(status);
        assertThat(saved.getPdfStorageKey()).isNotEqualTo(oldKey);
        assertThat(files()).containsExactly(saved.getPdfStorageKey());
        byte[] upright = read(saved.getPdfStorageKey());
        assertThat(saved.getFileSizeBytes()).isEqualTo(upright.length);
        assertThat(rotations(upright)).containsExactly(0, 90, 180, 270);
        // 이미 돌아간 쪽은 그 값에 더한다.
        byte[] again = PhotoPdfConverter.rotate(upright, angles, MAX_BYTES).orElseThrow();
        assertThat(rotations(again)).containsExactly(0, 180, 0, 180);
    }

    @ParameterizedTest(name = "UT-BE-HEALTH-211 [{index}] {0}")
    @CsvSource({"직원이 낸 PDF, false, 90", "쪽 수가 다른 각도, true, 90 90", "90도 단위가 아닌 각도, true, 45",
            "돌릴 쪽 없음, true, 0"})
    @DisplayName("UT-BE-HEALTH-211 직원이 낸 PDF는 각도가 와도 파일이 바뀌지 않는다")
    void keepsOtherPdf(String label, boolean ours, String angles) throws IOException {
        byte[] original = ours ? photoPdf(1) : employeePdf();
        String key = store(original);
        long id = insertPending(key, original.length);
        answer(succeeded("mg/dL", Stream.of(angles.split(" ")).map(Integer::valueOf).toList()));

        service(storage).process(List.of(id));

        assertKept(id, key, original);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-212 바로 세우기에 실패해도 원래 파일이 남고 읽기 결과는 저장된다")
    void keepsOriginalWhenRotationFails() throws IOException {
        byte[] original = photoPdf(1);
        String key = store(original);
        long id = insertPending(key, original.length);
        answer(succeeded("mg/dL", List.of(90)));
        PdfStorage readOnly = new PdfStorage() {
            @Override
            public Resource load(String storageKey) {
                return storage.load(storageKey);
            }

            @Override
            public String store(InputStreamSource pdf) {
                throw new PdfStorageException("저장 실패(가짜)");
            }

            @Override
            public void delete(String storageKey) {
                storage.delete(storageKey);
            }
        };

        service(readOnly).process(List.of(id));

        assertKept(id, key, original);
        assertThat(resultItemRepository.findByExamSubmissionIdOrderByIdAsc(id)).hasSize(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-213 DB 저장이 취소되거나 이미 처리된 결과지면 원래 파일은 남고 새 파일은 지워진다")
    void deletesNewFileWhenNotSaved() throws IOException {
        byte[] original = photoPdf(1);
        String key = store(original);
        // 단위가 DB 칸(30자)보다 길어 파일 위치를 바꾼 트랜잭션이 취소된다.
        long rolledBack = insertPending(key, original.length);
        answer(succeeded("가".repeat(31), List.of(90)));

        service(storage).process(List.of(rolledBack));

        assertThat(submissionRepository.findById(rolledBack).orElseThrow().getExtractionErrorCode())
                .isEqualTo("INTERNAL_ERROR");
        assertThat(submissionRepository.findById(rolledBack).orElseThrow().getPdfStorageKey()).isEqualTo(key);
        assertThat(files()).containsExactly(key);

        // 읽는 동안 다른 작업이 처리를 끝낸 결과지
        long finished = insertPending(key, original.length);
        when(extractionClient.extract(any())).thenAnswer(invocation -> {
            jdbc.update("UPDATE exam_submissions SET extraction_status = 'FAILED' WHERE id = ?", finished);
            return succeeded("mg/dL", List.of(90));
        });

        service(storage).process(List.of(finished));

        assertThat(submissionRepository.findById(finished).orElseThrow().getPdfStorageKey()).isEqualTo(key);
        assertThat(files()).containsExactly(key);
        assertThat(read(key)).isEqualTo(original);
    }

    private ExtractionService service(PdfStorage pdfStorage) {
        return new ExtractionService(submissionRepository, judgmentRepository, resultItemRepository, pdfStorage,
                extractionClient, transactionTemplate);
    }

    private void answer(ExtractionResult result) {
        when(extractionClient.extract(any())).thenReturn(result);
    }

    private ExtractionResult succeeded(String unit, List<Integer> angles) {
        var item = new ExtractionResult.Item("FBS", "공복혈당", null, "110", unit, null);
        return new ExtractionResult(ExtractionStatus.SUCCEEDED, null, "테스트직원일", null, List.of(), null,
                List.of(item), angles);
    }

    private void assertKept(long id, String key, byte[] original) throws IOException {
        ExamSubmission saved = submissionRepository.findById(id).orElseThrow();
        assertThat(saved.getExtractionStatus()).isEqualTo(ExtractionStatus.SUCCEEDED);
        assertThat(saved.getPdfStorageKey()).isEqualTo(key);
        assertThat(saved.getFileSizeBytes()).isEqualTo(original.length);
        assertThat(files()).containsExactly(key);
        assertThat(read(key)).isEqualTo(original);
    }

    private byte[] photoPdf(int pages) throws IOException {
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(200, 300, BufferedImage.TYPE_INT_RGB), "png", png);
        var photo = new MockMultipartFile("photos", "fake.png", "image/png", png.toByteArray());
        return photoPdfConverter.convert(new ArrayList<>(Collections.nCopies(pages, photo)), MAX_BYTES);
    }

    private byte[] employeePdf() throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.save(output);
            return output.toByteArray();
        }
    }

    private List<Integer> rotations(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            List<Integer> rotations = new ArrayList<>();
            document.getPages().forEach(page -> rotations.add(page.getRotation()));
            return rotations;
        }
    }

    private String store(byte[] pdf) {
        return storage.store(new ByteArrayResource(pdf));
    }

    private byte[] read(String key) throws IOException {
        return storage.load(key).getContentAsByteArray();
    }

    private List<String> files() throws IOException {
        try (Stream<Path> paths = Files.list(pdfDir)) {
            return paths.map(path -> path.getFileName().toString()).toList();
        }
    }

    private long insertPending(String pdfKey, int size) {
        return transactionTemplate.execute(tx -> {
            jdbc.update("""
                    INSERT INTO exam_submissions (exam_assignment_id, submitted_by_account_id, pdf_storage_key,
                        original_filename, file_size_bytes, submitted_at)
                    VALUES (?, ?, ?, '결과지(가짜).pdf', ?, UTC_TIMESTAMP())
                    """, assignmentId, accountId, pdfKey, size);
            return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        });
    }
}
