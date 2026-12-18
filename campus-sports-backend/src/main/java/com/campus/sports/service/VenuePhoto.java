package com.campus.sports.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

final class VenuePhoto {
    private static final int LIMIT = 1024 * 1024;

    private VenuePhoto() {}

    static byte[] validateAndEncode(MultipartFile file) {
        if (file.getSize() > LIMIT) throw new ResponseStatusException(PAYLOAD_TOO_LARGE, "裁剪后的图片不能超过 1 MB");
        if (file.isEmpty() || !"image/jpeg".equalsIgnoreCase(file.getContentType())) {
            throw new ResponseStatusException(BAD_REQUEST, "请上传裁剪后的 JPEG 图片");
        }
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(file.getBytes()))) {
            var reader = ImageIO.getImageReadersByFormatName("JPEG").next();
            try {
                // 先检查实际编码和像素尺寸，再解码并重新编码，丢弃文件名、元数据及附带内容。
                reader.setInput(input, true, true);
                if (reader.getWidth(0) != 960 || reader.getHeight(0) != 540) {
                    throw new ResponseStatusException(BAD_REQUEST, "请将场地图片裁剪至 960 × 540 像素");
                }
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(reader.read(0), "JPEG", output) || output.size() > LIMIT) {
                    throw new ResponseStatusException(BAD_REQUEST, "图片处理失败，请重新选择");
                }
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw new ResponseStatusException(BAD_REQUEST, "无法读取场地图片，请重新选择");
        }
    }
}
