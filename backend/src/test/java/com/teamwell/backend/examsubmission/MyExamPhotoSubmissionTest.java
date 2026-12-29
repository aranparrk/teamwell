package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 결과지 사진 제출(API-EMP-005의 photos) 테스트. MySQL이 필요하다.
 * 테스트마다 트랜잭션을 되돌린다. 사진은 테스트 안에서 만든 가짜 그림이다(COM-08).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class MyExamPhotoSubmissionTest {

    /** 무늬 사진을 이만큼 합치면 처음에는 10MB를 넘고, 한 번 더 줄이면 넘지 않는다. */
    private static final int PHOTOS_OVER_LIMIT_ONCE = 5;

    @TempDir
    static Path pdfDir;

    @DynamicPropertySource
    static void pdfStorageDir(DynamicPropertyRegistry registry) {
        registry.add("teamwell.pdf.storage-dir", () -> pdfDir.toString());
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${teamwell.exam-submission.consent-policy-version}")
    private String consentVersion;

    private ExamSubmissionTestSupport support;
    private String token;
    private long assignmentId;
    private int submissionsBefore;

    @BeforeEach
    void setUp() throws IOException {
        support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        token = support.login(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, 1903, 'ADDITIONAL', 1)",
                support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL));
        assignmentId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        submissionsBefore = submissionCount();
        try (Stream<Path> files = Files.list(pdfDir)) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
        }
    }

    @Test
    @DisplayName("UT-BE-EMP-068 사진 3장을 내면 보낸 순서대로 3쪽짜리 PDF 1개만 저장한다")
    void mergesPhotosInOrder() throws IOException {
        MvcTestResult result = submit(List.of(FakePhotos.jpeg(300, 400, Color.RED),
                FakePhotos.jpeg(300, 400, Color.GREEN), FakePhotos.png(300, 400, Color.BLUE)), consent());

        assertThat(result).hasStatus(HttpStatus.ACCEPTED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("originalFilename").asString()).isEqualTo("결과지_사진_3장.pdf");
        byte[] pdf = storedPdf();
        assertThat(data.path("fileSizeBytes").asLong()).isEqualTo(pdf.length);
        List<BufferedImage> pages = pageImages(pdf);
        assertThat(pages).hasSize(3);
        assertColor(pages.get(0), 150, 200, Color.RED);
        assertColor(pages.get(1), 150, 200, Color.GREEN);
        assertColor(pages.get(2), 150, 200, Color.BLUE);
    }

    @Test
    @DisplayName("UT-BE-EMP-069 옆으로 찍은 사진은 바로 세우고, 사진 속 위치 정보는 남기지 않는다")
    void rotatesAndRemovesLocation() throws IOException {
        String location = "FAKE-GPS-LOCATION";
        MockMultipartFile photo = FakePhotos.rotatedJpegWithLocation(location);
        assertThat(new String(photo.getBytes(), StandardCharsets.ISO_8859_1)).contains(location);

        assertThat(submit(List.of(photo), consent())).hasStatus(HttpStatus.ACCEPTED);

        byte[] pdf = storedPdf();
        assertThat(new String(pdf, StandardCharsets.ISO_8859_1)).doesNotContain(location, "Exif");
        BufferedImage page = pageImages(pdf).getFirst();
        assertThat(page.getWidth()).isEqualTo(200);
        assertThat(page.getHeight()).isEqualTo(400);
        assertColor(page, 100, 50, Color.RED);
        assertColor(page, 100, 350, Color.BLUE);
    }

    @Test
    @DisplayName("UT-BE-EMP-070 큰 사진만 긴 변 2500px로 줄이고, 투명한 배경은 흰색이 된다")
    void resizesAndFillsWhite() throws IOException {
        assertThat(submit(List.of(FakePhotos.jpeg(3000, 1500, Color.RED),
                FakePhotos.png(100, 80, new Color(0, 0, 0, 0))), consent())).hasStatus(HttpStatus.ACCEPTED);

        List<BufferedImage> pages = pageImages(storedPdf());
        assertThat(pages.get(0).getWidth()).isEqualTo(2500);
        assertThat(pages.get(0).getHeight()).isEqualTo(1250);
        assertThat(pages.get(1).getWidth()).isEqualTo(100);
        assertColor(pages.get(1), 50, 40, Color.WHITE);
    }

    @Test
    @DisplayName("UT-BE-EMP-071 11장이면 400, 한 장 10MB·합계 50MB·5천만 화소를 넘으면 413이고 저장하지 않는다")
    void rejectsTooMany() throws IOException {
        MockMultipartFile small = FakePhotos.jpeg(10, 10, Color.RED);
        assertRejected(submit(Collections.nCopies(11, small), consent()), HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED");
        MockMultipartFile tooBig = FakePhotos.photo("image/jpeg", Arrays.copyOf(bytes(small), 10_485_761));
        assertRejected(submit(List.of(tooBig), consent()), HttpStatus.CONTENT_TOO_LARGE, "FILE_TOO_LARGE");
        MockMultipartFile nineMegabytes = FakePhotos.photo("image/jpeg", Arrays.copyOf(bytes(small), 9_000_000));
        assertRejected(submit(Collections.nCopies(6, nineMegabytes), consent()), HttpStatus.CONTENT_TOO_LARGE,
                "FILE_TOO_LARGE");
        assertRejected(submit(List.of(FakePhotos.png(8000, 6300, Color.WHITE)), consent()),
                HttpStatus.CONTENT_TOO_LARGE, "FILE_TOO_LARGE");
    }

    @Test
    @DisplayName("UT-BE-EMP-072 HEIC, 내용이 다른 파일, 깨진 사진은 415이고 저장하지 않는다")
    void rejectsUnreadable() throws IOException {
        byte[] jpegHeaderOnly = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 1, 2};
        for (MockMultipartFile photo : List.of(
                FakePhotos.photo("image/heic", new byte[] {0, 0, 0, 24, 'f', 't', 'y', 'p'}),
                FakePhotos.photo("image/jpeg", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)),
                FakePhotos.photo("image/jpeg", jpegHeaderOnly))) {
            assertRejected(submit(List.of(FakePhotos.jpeg(10, 10, Color.RED), photo), consent()),
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE");
        }
    }

    @Test
    @DisplayName("UT-BE-EMP-073 PDF와 사진을 함께 보내면 400")
    void rejectsBothKinds() throws IOException {
        var pdf = new MockMultipartFile("file", "a.pdf", "application/pdf",
                "%PDF-1.7".getBytes(StandardCharsets.US_ASCII));

        assertRejected(submit(List.of(pdf, FakePhotos.jpeg(10, 10, Color.RED)), consent()), HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED");
    }

    @Test
    @DisplayName("UT-BE-EMP-074 사진도 동의가 필요하고, 다시 낼 수 없는 상태에서는 409")
    void appliesSameRules() throws IOException {
        List<MockMultipartFile> photos = List.of(FakePhotos.jpeg(10, 10, Color.RED));
        assertRejected(submit(photos, Map.of("consentPolicyVersion", consentVersion)), HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED");
        assertRejected(submit(photos, Map.of("consentAgreed", "true", "consentPolicyVersion", "old-version")),
                HttpStatus.CONFLICT, "CONSENT_VERSION_MISMATCH");

        assertThat(submit(photos, consent())).hasStatus(HttpStatus.ACCEPTED);
        MvcTestResult again = submit(photos, consent());

        assertThat(again).hasStatus(HttpStatus.CONFLICT);
        assertThat(submissionCount()).isEqualTo(submissionsBefore + 1);
    }

    @Test
    @DisplayName("UT-BE-EMP-063 합친 PDF가 10MB를 넘으면 413이고 저장하지 않는다")
    void rejectsTooLargeResult() throws IOException {
        MockMultipartFile noise = FakePhotos.noiseJpeg(2500, 1800);

        assertRejected(submit(Collections.nCopies(10, noise), consent()), HttpStatus.CONTENT_TOO_LARGE,
                "FILE_TOO_LARGE");
    }

    @Test
    @DisplayName("UT-BE-EMP-067 합친 PDF가 10MB를 넘으면 긴 변 2000px로 한 번 더 줄여서 받는다")
    void shrinksOnceMore() throws IOException {
        MockMultipartFile noise = FakePhotos.noiseJpeg(2500, 1800);

        assertThat(submit(Collections.nCopies(PHOTOS_OVER_LIMIT_ONCE, noise), consent()))
                .hasStatus(HttpStatus.ACCEPTED);

        byte[] pdf = storedPdf();
        assertThat(pdf.length).isLessThanOrEqualTo(10_485_760);
        assertThat(pageImages(pdf).getFirst().getWidth()).isEqualTo(2000);
    }

    @Test
    @DisplayName("UT-BE-EMP-064 사진 제출을 켠 서버는 일정 상세에 photoSubmissionEnabled=true를 준다")
    void detailShowsEnabled() {
        MvcTestResult result = mvc.get().uri("/api/v1/employees/me/exam-assignments/" + assignmentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();

        assertThat(body(result).path("data").path("photoSubmissionEnabled").asBoolean()).isTrue();
    }

    private static byte[] bytes(MockMultipartFile file) throws IOException {
        return file.getBytes();
    }

    private void assertRejected(MvcTestResult result, HttpStatus status, String code) throws IOException {
        assertThat(result).hasStatus(status);
        assertThat(body(result).path("error").path("code").asString()).isEqualTo(code);
        assertThat(submissionCount()).isEqualTo(submissionsBefore);
        try (Stream<Path> files = Files.list(pdfDir)) {
            assertThat(files).isEmpty();
        }
    }

    private byte[] storedPdf() throws IOException {
        try (Stream<Path> files = Files.list(pdfDir)) {
            List<Path> stored = files.toList();
            assertThat(stored).hasSize(1);
            return Files.readAllBytes(stored.getFirst());
        }
    }

    private static List<BufferedImage> pageImages(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            List<BufferedImage> images = new ArrayList<>();
            for (PDPage page : document.getPages()) {
                for (COSName name : page.getResources().getXObjectNames()) {
                    images.add(((PDImageXObject) page.getResources().getXObject(name)).getImage());
                }
            }
            return images;
        }
    }

    // JPEG은 색이 조금 달라져서 가까운 값이면 같은 색으로 본다.
    private static void assertColor(BufferedImage image, int x, int y, Color expected) {
        Color actual = new Color(image.getRGB(x, y));
        assertThat(Math.abs(actual.getRed() - expected.getRed())
                + Math.abs(actual.getGreen() - expected.getGreen())
                + Math.abs(actual.getBlue() - expected.getBlue())).isLessThan(30);
    }

    private int submissionCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM exam_submissions", Integer.class);
    }

    private Map<String, String> consent() {
        return Map.of("consentAgreed", "true", "consentPolicyVersion", consentVersion);
    }

    private MvcTestResult submit(List<MockMultipartFile> files, Map<String, String> params) {
        var request = mvc.post().uri("/api/v1/employees/me/exam-assignments/" + assignmentId + "/submissions")
                .multipart();
        files.forEach(request::file);
        params.forEach(request::param);
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return request.exchange();
    }

    private JsonNode body(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }
}
