package com.momoji.backend;

import com.momoji.backend.config.AppProperties;
import com.momoji.backend.security.AdminPrincipal;
import com.momoji.backend.security.JwtService;
import com.momoji.backend.service.PdfService;
import com.momoji.backend.service.QrService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ServicesUnitTest {

    @Test
    void jwtRoundTripPreservesAdminClaims() {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret("momoji_secret_jwt_token_key_change_this_for_production");
        props.getJwt().setExpiresIn("8h");

        JwtService jwtService = new JwtService(props);
        assertEquals(Duration.ofHours(8), jwtService.getExpiresIn());

        String token = jwtService.generateToken("66c1234567890abcdef12345", "admin@momoji.com", "admin");
        AdminPrincipal principal = jwtService.verifyToken(token);

        assertEquals("66c1234567890abcdef12345", principal.id());
        assertEquals("admin@momoji.com", principal.email());
        assertEquals("admin", principal.role());
    }

    @Test
    void qrAndPdfGenerationProduceValidOutput() throws Exception {
        QrService qrService = new QrService();
        byte[] qrPng = qrService.generateQRBuffer("table1");
        assertTrue(qrPng.length > 100);
        assertEquals((byte) 0x89, qrPng[0]);
        assertEquals((byte) 'P', qrPng[1]);

        String dataUrl = qrService.generateQRDataURL("table1");
        assertTrue(dataUrl.startsWith("data:image/png;base64,"));

        PdfService pdfService = new PdfService();
        byte[] qrPdf = pdfService.createTableQRPDF(1, qrPng);
        assertTrue(new String(qrPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));

        PdfService.AnalyticsReportData reportData = new PdfService.AnalyticsReportData(
                1250.0,
                3,
                2,
                List.of(new PdfService.TableBreakdownRow(1, 1250.0, 3)),
                "2026-12-01",
                "2026-12-03"
        );
        byte[] analyticsPdf = pdfService.createAnalyticsPDF(reportData);
        assertTrue(new String(analyticsPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));
    }
}
