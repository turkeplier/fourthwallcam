package com.fourthwallcam;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

// RGBA (alt satir once) piksel dizisini JPEG'e cevirir.
final class JpegEncoder {

    private JpegEncoder() {
    }

    static byte[] encode(byte[] rgba, int w, int h) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();

        for (int y = 0; y < h; y++) {
            int src = (h - 1 - y) * w * 4;
            int dst = y * w;
            for (int x = 0; x < w; x++) {
                int r = rgba[src] & 0xFF;
                int g = rgba[src + 1] & 0xFF;
                int b = rgba[src + 2] & 0xFF;
                px[dst + x] = (r << 16) | (g << 8) | b;
                src += 4;
            }
        }

        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.8f);

            ByteArrayOutputStream bos = new ByteArrayOutputStream(w * h / 4);
            ImageOutputStream ios = ImageIO.createImageOutputStream(bos);
            writer.setOutput(ios);
            writer.write(null, new IIOImage(img, null, null), param);
            ios.close();
            return bos.toByteArray();
        } finally {
            writer.dispose();
        }
    }
}
