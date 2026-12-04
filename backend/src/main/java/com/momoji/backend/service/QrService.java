package com.momoji.backend.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageConfig;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Map;

@Service
public class QrService {

    private static final int DARK_COLOR = 0xFF061C15;
    private static final int LIGHT_GREEN = 0xFFB1E09D;
    private static final int LIGHT_WHITE = 0xFFFFFFFF;
    private static final int QR_PIXEL_SIZE = 400;

    public String generateQRDataURL(String token) throws Exception {
        byte[] png = generatePng(token, DARK_COLOR, LIGHT_GREEN);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
    }

    public byte[] generateQRBuffer(String token) throws Exception {
        return generatePng(token, DARK_COLOR, LIGHT_WHITE);
    }

    private byte[] generatePng(String token, int darkArgb, int lightArgb) throws Exception {
        String url = "http://localhost:5173/menu?table=" + token;
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H);
        hints.put(EncodeHintType.MARGIN, 2);

        QRCodeWriter writer = new QRCodeWriter();
        BitMatrix matrix = writer.encode(url, BarcodeFormat.QR_CODE, QR_PIXEL_SIZE, QR_PIXEL_SIZE, hints);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out, new MatrixToImageConfig(darkArgb, lightArgb));
        return out.toByteArray();
    }
}
