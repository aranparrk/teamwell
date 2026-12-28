package com.teamwell.backend.examsubmission;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import javax.imageio.ImageIO;

import org.springframework.mock.web.MockMultipartFile;

/** 사진 제출 테스트에 쓰는 가짜 그림. 실제 결과지 사진은 쓰지 않는다(COM-08). */
final class FakePhotos {

    private FakePhotos() {
    }

    static MockMultipartFile jpeg(int width, int height, Color color) {
        return photo("image/jpeg", encode(filled(width, height, color), "jpg"));
    }

    static MockMultipartFile png(int width, int height, Color color) {
        return photo("image/png", encode(filled(width, height, color), "png"));
    }

    /** 압축이 거의 안 되는 무늬라 합치면 파일이 커진다. */
    static MockMultipartFile noiseJpeg(int width, int height) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var random = new Random(1);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, random.nextInt());
            }
        }
        return photo("image/jpeg", encode(image, "jpg"));
    }

    static MockMultipartFile photo(String contentType, byte[] content) {
        return new MockMultipartFile("photos", "가짜사진", contentType, content);
    }

    /**
     * 휴대폰을 옆으로 눕혀 찍은 것처럼 만든 JPG. 저장된 그림은 가로이고(왼쪽 빨강, 오른쪽 파랑),
     * EXIF 방향 값 6(오른쪽으로 90도 돌려 보기)과 가짜 위치 문구가 들어 있다.
     */
    static MockMultipartFile rotatedJpegWithLocation(String location) {
        var image = filled(400, 200, Color.RED);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.BLUE);
        graphics.fillRect(200, 0, 200, 200);
        graphics.dispose();
        byte[] jpeg = encode(image, "jpg");

        byte[] text = (location + "\0").getBytes(StandardCharsets.US_ASCII);
        // TIFF 머리(8) + 항목 수(2) + 항목 2개(24) + 다음 IFD 위치(4) 뒤에 문구를 둔다.
        int textOffset = 38;
        ByteBuffer tiff = ByteBuffer.allocate(textOffset + text.length).order(ByteOrder.LITTLE_ENDIAN);
        tiff.put((byte) 'I').put((byte) 'I').putShort((short) 42).putInt(8).putShort((short) 2);
        tiff.putShort((short) 0x010E).putShort((short) 2).putInt(text.length).putInt(textOffset);
        tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1).putInt(6);
        tiff.putInt(0).put(text);

        var output = new ByteArrayOutputStream();
        output.write(jpeg, 0, 2);
        int length = 2 + 6 + tiff.capacity();
        output.write(0xFF);
        output.write(0xE1);
        output.write(length >> 8);
        output.write(length & 0xFF);
        output.writeBytes("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
        output.writeBytes(tiff.array());
        output.write(jpeg, 2, jpeg.length - 2);
        return photo("image/jpeg", output.toByteArray());
    }

    private static BufferedImage filled(int width, int height, Color color) {
        var image = new BufferedImage(width, height,
                color.getAlpha() < 255 ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        return image;
    }

    private static byte[] encode(BufferedImage image, String format) {
        try (var output = new ByteArrayOutputStream()) {
            ImageIO.write(image, format, output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
