package com.momoji.backend.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Service
public class PdfService {

    private static final Color BG_FOREST = new Color(0x06, 0x1C, 0x15);
    private static final Color CARD_FOREST = new Color(0x0A, 0x27, 0x1D);
    private static final Color PRIMARY_GREEN = new Color(0xB1, 0xE0, 0x9D);
    private static final Color ACCENT_SLATE = new Color(0x82, 0xA8, 0x9C);
    private static final Color WHITE = Color.WHITE;

    public record TableBreakdownRow(int tableNumber, double revenue, long orderCount) {
    }

    public record AnalyticsReportData(
            double totalRevenue,
            long totalOrders,
            long totalSessions,
            List<TableBreakdownRow> tableBreakdown,
            String startDate,
            String endDate
    ) {
    }

    private static class DarkBackgroundEvent extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte canvas = writer.getDirectContentUnder();
            canvas.saveState();
            canvas.setColorFill(BG_FOREST);
            Rectangle page = document.getPageSize();
            canvas.rectangle(0, 0, page.getWidth(), page.getHeight());
            canvas.fill();
            canvas.restoreState();
        }
    }

    public byte[] createTableQRPDF(int tableNumber, byte[] qrBuffer) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 50, 50, 80, 50);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        writer.setPageEvent(new DarkBackgroundEvent());
        doc.open();

        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 44, PRIMARY_GREEN);
        Paragraph title = new Paragraph("MOMOJI", titleFont);
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingAfter(12);
        doc.add(title);

        Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 20, ACCENT_SLATE);
        Paragraph sub = new Paragraph("Scan to View Menu & Order", subFont);
        sub.setAlignment(Element.ALIGN_CENTER);
        sub.setSpacingAfter(40);
        doc.add(sub);

        Image qrImg = Image.getInstance(qrBuffer);
        qrImg.scaleAbsolute(320, 320);
        qrImg.setAlignment(Element.ALIGN_CENTER);
        doc.add(qrImg);

        Font tableFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 36, PRIMARY_GREEN);
        Paragraph tableLabel = new Paragraph("TABLE " + tableNumber, tableFont);
        tableLabel.setAlignment(Element.ALIGN_CENTER);
        tableLabel.setSpacingBefore(40);
        doc.add(tableLabel);

        doc.close();
        return out.toByteArray();
    }

    public byte[] createAnalyticsPDF(AnalyticsReportData data) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 50, 50, 55, 50);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        writer.setPageEvent(new DarkBackgroundEvent());
        doc.open();

        Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 32, PRIMARY_GREEN);
        Paragraph header = new Paragraph("MOMOJI ANALYTICS", headerFont);
        header.setAlignment(Element.ALIGN_CENTER);
        header.setSpacingAfter(8);
        doc.add(header);

        String dateText = (data.startDate() != null && !data.startDate().isBlank()
                && data.endDate() != null && !data.endDate().isBlank())
                ? "Report Period: " + data.startDate() + " to " + data.endDate()
                : "Generated on: " + LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);

        Font dateFont = FontFactory.getFont(FontFactory.HELVETICA, 14, ACCENT_SLATE);
        Paragraph datePara = new Paragraph(dateText, dateFont);
        datePara.setAlignment(Element.ALIGN_CENTER);
        datePara.setSpacingAfter(28);
        doc.add(datePara);

        Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, PRIMARY_GREEN);
        Paragraph overviewHeading = new Paragraph("Overview Dashboard", sectionFont);
        overviewHeading.setSpacingAfter(10);
        doc.add(overviewHeading);

        String avgOrderVal = data.totalOrders() > 0
                ? String.format(Locale.US, "%.2f", data.totalRevenue() / data.totalOrders())
                : "0";

        PdfPTable dashboardCard = new PdfPTable(1);
        dashboardCard.setWidthPercentage(100);
        dashboardCard.setSpacingAfter(24);
        PdfPCell cardCell = new PdfPCell();
        cardCell.setBackgroundColor(CARD_FOREST);
        cardCell.setBorder(Rectangle.NO_BORDER);
        cardCell.setPadding(16);

        Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 12, WHITE);
        cardCell.addElement(new Paragraph(String.format(Locale.US, "Total Revenue:  INR %.2f", data.totalRevenue()), bodyFont));
        cardCell.addElement(new Paragraph("Total Orders:   " + data.totalOrders(), bodyFont));
        cardCell.addElement(new Paragraph("Total Sessions: " + data.totalSessions(), bodyFont));
        cardCell.addElement(new Paragraph("Average Order Value:  INR " + avgOrderVal, bodyFont));
        dashboardCard.addCell(cardCell);
        doc.add(dashboardCard);

        Paragraph tableHeading = new Paragraph("Table Performance Summary", sectionFont);
        tableHeading.setSpacingAfter(10);
        doc.add(tableHeading);

        PdfPTable table = new PdfPTable(new float[]{1f, 1f, 1f});
        table.setWidthPercentage(100);

        Font colHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, ACCENT_SLATE);
        addHeaderCell(table, "Table Number", colHeaderFont);
        addHeaderCell(table, "Orders Placed", colHeaderFont);
        addHeaderCell(table, "Total Revenue", colHeaderFont);

        for (TableBreakdownRow row : data.tableBreakdown()) {
            addBodyCell(table, "Table " + row.tableNumber(), bodyFont);
            addBodyCell(table, String.valueOf(row.orderCount()), bodyFont);
            addBodyCell(table, String.format(Locale.US, "INR %.2f", row.revenue()), bodyFont);
        }

        doc.add(table);
        doc.close();
        return out.toByteArray();
    }

    private void addHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColorBottom(ACCENT_SLATE);
        cell.setBorderWidthBottom(1f);
        cell.setPaddingBottom(8);
        cell.setPaddingTop(4);
        table.addCell(cell);
    }

    private void addBodyCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingTop(6);
        cell.setPaddingBottom(6);
        table.addCell(cell);
    }
}
