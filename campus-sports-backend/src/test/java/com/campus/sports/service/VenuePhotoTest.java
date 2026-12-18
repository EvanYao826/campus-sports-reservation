package com.campus.sports.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.HttpStatus.*;

class VenuePhotoTest {
    private MockMultipartFile file(byte[] bytes) {
        return new MockMultipartFile("photo", "venue.jpg", "image/jpeg", bytes);
    }

    private byte[] encode(int width, String format) throws IOException {
        var stream = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, 540, BufferedImage.TYPE_INT_RGB), format, stream);
        return stream.toByteArray();
    }

    @Test
    void acceptsTheBrowserCropAndRemovesTrailingBytes() throws IOException {
        var stream = new ByteArrayOutputStream();
        stream.write(encode(960, "JPEG"));
        stream.write(42);
        byte[] result = VenuePhoto.validateAndEncode(file(stream.toByteArray()));
        var image = ImageIO.read(new ByteArrayInputStream(result));
        assertEquals(960, image.getWidth());
        assertEquals(540, image.getHeight());
        assertEquals(0xd9, result[result.length - 1] & 0xff);
    }

    @Test
    void rejectsInvalidSizeAndDisguisedFiles() throws IOException {
        for (var bytes : new byte[][] {new byte[0], new byte[]{1,2,3}, encode(959, "JPEG"), encode(960, "PNG")}) {
            var ex = assertThrows(ResponseStatusException.class, () -> VenuePhoto.validateAndEncode(file(bytes)));
            assertEquals(BAD_REQUEST, ex.getStatusCode());
        }
        var ex = assertThrows(ResponseStatusException.class,
                () -> VenuePhoto.validateAndEncode(file(new byte[1024 * 1024 + 1])));
        assertEquals(PAYLOAD_TOO_LARGE, ex.getStatusCode());
    }
}
