package com.teamwell.backend.examsubmission;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.BufferUnderflowException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import net.coobird.thumbnailator.Thumbnails;
import net.coobird.thumbnailator.util.exif.ExifFilterUtils;
import net.coobird.thumbnailator.util.exif.ExifUtils;
import net.coobird.thumbnailator.util.exif.Orientation;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * 결과지 사진 여러 장을 PDF 1개로 합친다. 사진은 픽셀만 다시 그려 넣으므로 촬영 위치 같은 EXIF 정보가 남지 않는다.
 * 사진 내용과 파일 이름은 건강정보일 수 있어 로그에 남기지 않는다(COM-08).
 */
@Component
public class PhotoPdfConverter {

    /** 펼치면 메모리를 많이 쓰는 큰 사진을 막는 상한(5천만 화소). */
    static final long MAX_PIXELS = 50_000_000;
    // 앞의 값으로 만들고, 상한을 넘을 때만 다음 값으로 한 번 더 줄인다. 글자가 읽혀야 해서 그 아래로는 줄이지 않는다.
    private static final List<Quality> QUALITIES = List.of(new Quality(2500, 0.8f), new Quality(2000, 0.7f));

    // 우리가 사진으로 만든 PDF라는 표시. 직원이 낸 PDF 원본은 바꾸지 않기 위해 파일 이름 대신 이 값으로 구분한다.
    private static final String CREATOR = "TeamWell-Photo";

    private static final Logger log = LoggerFactory.getLogger(PhotoPdfConverter.class);

    /** 긴 변의 최대 픽셀 수와 JPEG 화질(0~1). */
    private record Quality(int maxSidePixels, float jpegQuality) {
    }

    /**
     * 받은 순서대로 한 장을 한 쪽에 넣는다. 방향 기록이 있는 사진은 바로 세운다.
     *
     * @param photos 형식과 크기 검사를 마친 JPG·PNG 사진
     * @param maxBytes PDF 크기 상한
     * @return PDF 내용
     * @throws BusinessException UNSUPPORTED_MEDIA_TYPE(읽을 수 없는 사진), FILE_TOO_LARGE(화소 초과, 줄여도 상한 초과),
     *         SERVICE_UNAVAILABLE(PDF를 만들지 못함)
     */
    public byte[] convert(List<MultipartFile> photos, long maxBytes) {
        for (Quality quality : QUALITIES) {
            byte[] pdf = toPdf(photos, quality);
            if (pdf.length <= maxBytes) {
                return pdf;
            }
        }
        throw new BusinessException(ErrorCode.FILE_TOO_LARGE, "사진을 합친 파일이 10MB를 넘어요. 장수를 줄여 주세요.");
    }

    /**
     * 우리가 사진으로 만든 PDF의 쪽을 시계 방향으로 더 돌린다. 쪽의 회전 값만 바꿔 화질은 그대로다.
     *
     * @param angles 쪽마다 더 돌릴 각도(0, 90, 180, 270)
     * @param maxBytes PDF 크기 상한
     * @return 바꾼 PDF. 우리가 만든 PDF가 아니거나, 각도가 쪽과 맞지 않거나, 돌릴 쪽이 없거나, 상한을 넘으면 빈 값
     * @throws IOException PDF를 읽거나 저장할 수 없을 때
     */
    static Optional<byte[]> rotate(byte[] pdf, List<Integer> angles, long maxBytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (!CREATOR.equals(document.getDocumentInformation().getCreator())
                    || angles.size() != document.getNumberOfPages()
                    || !angles.stream().allMatch(PhotoPdfConverter::isRightAngle)
                    || angles.stream().allMatch(angle -> angle == 0)) {
                return Optional.empty();
            }
            for (int i = 0; i < angles.size(); i++) {
                PDPage page = document.getPage(i);
                page.setRotation(Math.floorMod(page.getRotation() + angles.get(i), 360));
            }
            document.save(output);
            return output.size() <= maxBytes ? Optional.of(output.toByteArray()) : Optional.empty();
        }
    }

    private static boolean isRightAngle(Integer angle) {
        return angle != null && (angle == 0 || angle == 90 || angle == 180 || angle == 270);
    }

    private byte[] toPdf(List<MultipartFile> photos, Quality quality) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            // 메모리를 아끼려고 한 장씩 읽어 넣는다.
            for (MultipartFile photo : photos) {
                addPage(document, readUpright(photo, quality.maxSidePixels()), quality.jpegQuality());
            }
            document.getDocumentInformation().setCreator(CREATOR);
            document.save(output);
            return output.toByteArray();
        } catch (IOException e) {
            log.error("사진을 PDF로 만들지 못했습니다.", e);
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE,
                    "사진을 PDF로 만들지 못했습니다. 잠시 후 다시 시도해 주세요.");
        }
    }

    private BufferedImage readUpright(MultipartFile photo, int maxSidePixels) {
        try {
            double scale = Math.min(1.0, (double) maxSidePixels / longerSide(photo));
            BufferedImage image;
            try (InputStream content = photo.getInputStream()) {
                // Thumbnailator의 자동 회전은 ImageIO 캐시 설정에 따라 방향 기록을 놓칠 때가 있어 직접 돌린다.
                image = Thumbnails.of(content).useExifOrientation(false).scale(scale).asBufferedImage();
            }
            Orientation orientation = readOrientation(photo);
            return onWhite(orientation == null
                    ? image : ExifFilterUtils.getFilterForOrientation(orientation).apply(image));
        } catch (BusinessException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // 깨진 사진은 ImageIO가 IOException 말고 다른 예외를 던지기도 한다.
            throw unreadable();
        }
    }

    // JPG 앞부분의 조각(FF + 종류 + 길이)을 차례로 넘기며 EXIF 조각(FF E1)을 찾는다. 없거나 깨졌으면 null이다.
    private Orientation readOrientation(MultipartFile photo) throws IOException {
        try (DataInputStream content = new DataInputStream(new BufferedInputStream(photo.getInputStream()))) {
            if (content.readUnsignedShort() != 0xFFD8) {
                return null;   // PNG
            }
            while (true) {
                int marker = content.readUnsignedShort();
                // FFDA부터는 그림 내용이다. 조각 표시가 아니면 더 읽지 않는다.
                if (marker == 0xFFDA || marker >> 8 != 0xFF) {
                    return null;
                }
                byte[] segment = content.readNBytes(content.readUnsignedShort() - 2);
                if (marker == 0xFFE1 && segment.length > 4
                        && "Exif".equals(new String(segment, 0, 4, StandardCharsets.US_ASCII))) {
                    return ExifUtils.getOrientationFromExif(segment);
                }
            }
        } catch (EOFException | IllegalArgumentException | BufferUnderflowException e) {
            // 방향 기록만 깨진 사진은 돌리지 않고 그대로 쓴다.
            return null;
        }
    }

    // 픽셀을 펼치기 전에 가로·세로만 읽는다.
    private int longerSide(MultipartFile photo) throws IOException {
        try (InputStream content = photo.getInputStream();
                ImageInputStream input = ImageIO.createImageInputStream(content)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw unreadable();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MAX_PIXELS) {
                    throw new BusinessException(ErrorCode.FILE_TOO_LARGE,
                            "사진 화소가 너무 커요. 5천만 화소 이하 사진을 올려 주세요.");
                }
                return Math.max(width, height);
            } finally {
                reader.dispose();
            }
        }
    }

    private BusinessException unreadable() {
        return new BusinessException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "읽을 수 없는 사진이 있어요. 다른 사진을 올려 주세요.");
    }

    // JPEG에는 투명이 없어, 투명한 부분이 검게 나오지 않게 흰 바탕에 그린다.
    private BufferedImage onWhite(BufferedImage image) {
        var canvas = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = canvas.createGraphics();
        graphics.drawImage(image, 0, 0, Color.WHITE, null);
        graphics.dispose();
        return canvas;
    }

    // 쪽 비율은 사진을 따르고, 긴 변은 A4의 긴 변에 맞춘다.
    private void addPage(PDDocument document, BufferedImage image, float jpegQuality) throws IOException {
        float ratio = PDRectangle.A4.getHeight() / Math.max(image.getWidth(), image.getHeight());
        var page = new PDPage(new PDRectangle(image.getWidth() * ratio, image.getHeight() * ratio));
        document.addPage(page);
        // createFromStream은 원본을 그대로 넣어 위치 정보가 남으므로 쓰지 않는다.
        var jpeg = JPEGFactory.createFromImage(document, image, jpegQuality);
        try (var stream = new PDPageContentStream(document, page)) {
            stream.drawImage(jpeg, 0, 0, page.getMediaBox().getWidth(), page.getMediaBox().getHeight());
        }
    }
}
