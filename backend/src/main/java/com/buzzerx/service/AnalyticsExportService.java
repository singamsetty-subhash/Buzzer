package com.buzzerx.service;

import com.buzzerx.dto.BuzzerDtos.*;
import com.buzzerx.entity.*;
import com.buzzerx.repository.AdminActionRepository;
import com.buzzerx.repository.BuzzerEventRepository;
import com.buzzerx.repository.RoundRepository;
import com.buzzerx.util.PrecisionTimestamp;
import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Service
public class AnalyticsExportService {
    private final BuzzerEventRepository eventRepository;
    private final RoundRepository roundRepository;
    private final AdminActionRepository adminActionRepository;

    public AnalyticsExportService(
            BuzzerEventRepository eventRepository,
            RoundRepository roundRepository,
            AdminActionRepository adminActionRepository) {
        this.eventRepository = eventRepository;
        this.roundRepository = roundRepository;
        this.adminActionRepository = adminActionRepository;
    }

    @Transactional(readOnly = true)
    public AnalyticsOverviewDto getAnalyticsOverview(Long roundId) {
        long totalPresses;
        long accepted;
        long rejected;
        BuzzerEventDto firstPress = null;
        List<BuzzerEventDto> sequence = List.of();

        if (roundId != null) {
            totalPresses = eventRepository.countByRoundId(roundId);
            accepted = eventRepository.countByRoundIdAndAcceptanceStatus(roundId, AcceptanceStatus.ACCEPTED);
            rejected = eventRepository.countByRoundIdAndAcceptanceStatus(roundId, AcceptanceStatus.REJECTED);
            Round r = roundRepository.findById(roundId).orElse(null);
            if (r != null) {
                List<BuzzerEvent> seq = eventRepository
                        .findByRoundIdAndCycleNumberAndAcceptanceStatusOrderByRoundPressSequenceAsc(
                                roundId, r.getCycleNumber(), AcceptanceStatus.ACCEPTED);
                sequence = seq.stream().map(BuzzerMapper::toEventDto).toList();
                if (!sequence.isEmpty()) firstPress = sequence.get(0);
            }
        } else {
            totalPresses = eventRepository.count();
            accepted = eventRepository.countByAcceptanceStatus(AcceptanceStatus.ACCEPTED);
            rejected = eventRepository.countByAcceptanceStatus(AcceptanceStatus.REJECTED);
            sequence = eventRepository.findTop100ByOrderByEventSequenceDesc().stream()
                    .filter(e -> e.getAcceptanceStatus() == AcceptanceStatus.ACCEPTED)
                    .map(BuzzerMapper::toEventDto)
                    .toList();
            if (!sequence.isEmpty()) firstPress = sequence.get(sequence.size() - 1);
        }

        List<ParticipantStatDto> partStats = new ArrayList<>();
        for (Object[] row : eventRepository.aggregateParticipantStats(roundId)) {
            partStats.add(new ParticipantStatDto(
                    ((Number) row[0]).longValue(),
                    (String) row[1],
                    (String) row[2],
                    (String) row[3],
                    ((Number) row[4]).longValue(),
                    ((Number) row[5]).longValue(),
                    ((Number) row[6]).longValue(),
                    ((Number) row[7]).longValue()
            ));
        }

        List<RoundStatDto> roundStats = new ArrayList<>();
        List<Round> rounds = roundRepository.findAll();
        for (Round r : rounds) {
            long rt = eventRepository.countByRoundId(r.getId());
            long ra = eventRepository.countByRoundIdAndAcceptanceStatus(r.getId(), AcceptanceStatus.ACCEPTED);
            long rr = eventRepository.countByRoundIdAndAcceptanceStatus(r.getId(), AcceptanceStatus.REJECTED);
            List<BuzzerEvent> f = eventRepository
                    .findByRoundIdAndCycleNumberAndAcceptanceStatusOrderByRoundPressSequenceAsc(
                            r.getId(), r.getCycleNumber(), AcceptanceStatus.ACCEPTED);
            roundStats.add(new RoundStatDto(
                    r.getId(), r.getRoundNumber(), r.getName(), r.getBuzzerMode(), r.getStatus(),
                    r.getResetCount(), rt, ra, rr, f.isEmpty() ? null : BuzzerMapper.toEventDto(f.get(0))
            ));
        }

        List<AdminActionDto> actions = (roundId != null
                ? adminActionRepository.findByRoundIdOrderByCreatedAtDesc(roundId, PageRequest.of(0, 50)).getContent()
                : adminActionRepository.findTop50ByOrderByCreatedAtDesc())
                .stream().map(BuzzerMapper::toAdminActionDto).toList();

        return new AnalyticsOverviewDto(totalPresses, accepted, rejected, firstPress, sequence, partStats, roundStats, actions);
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(Long roundId) {
        List<BuzzerEvent> events = loadEventsForExport(roundId);
        StringBuilder sb = new StringBuilder();
        sb.append("EventSequence,RoundPressSequence,EventID,CompetitionID,RoundID,Cycle,ParticipantName,StudentID,Department,Status,RejectionReason,ServerTimestampUTC,EpochSeconds,Nanoseconds,Microseconds,ClientEventTimeMs,ProcessingNode\n");
        for (BuzzerEvent e : events) {
            sb.append(e.getEventSequence()).append(',')
              .append(e.getRoundPressSequence() != null ? e.getRoundPressSequence() : "").append(',')
              .append(csvEscape(e.getEventId())).append(',')
              .append(e.getCompetitionId()).append(',')
              .append(e.getRoundId()).append(',')
              .append(e.getCycleNumber()).append(',')
              .append(csvEscape(e.getParticipantName())).append(',')
              .append(csvEscape(e.getStudentId())).append(',')
              .append(csvEscape(e.getDepartment())).append(',')
              .append(e.getAcceptanceStatus().name()).append(',')
              .append(csvEscape(e.getRejectionReason())).append(',')
              .append(csvEscape(e.getServerTimestampDisplay())).append(',')
              .append(e.getServerEpochSeconds()).append(',')
              .append(PrecisionTimestamp.formatNanosPadded(e.getServerNanos())).append(',')
              .append(PrecisionTimestamp.formatMicros(e.getServerNanos())).append(',')
              .append(e.getClientEventTimeMs() != null ? e.getClientEventTimeMs() : "").append(',')
              .append(csvEscape(e.getProcessingNode()))
              .append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Transactional(readOnly = true)
    public byte[] exportExcel(Long roundId) {
        List<BuzzerEvent> events = loadEventsForExport(roundId);
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("BuzzerX Events");
            String[] headers = {
                    "Event Seq", "Round Seq", "Event ID", "Round ID", "Cycle",
                    "Participant Name", "Student ID", "Department", "Status",
                    "Rejection Reason", "Server Timestamp (UTC, 9-digit)", "Epoch Seconds", "Nanoseconds"
            };

            CellStyle headerStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(hf);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int r = 1;
            for (BuzzerEvent e : events) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(e.getEventSequence());
                row.createCell(1).setCellValue(e.getRoundPressSequence() != null ? String.valueOf(e.getRoundPressSequence()) : "-");
                row.createCell(2).setCellValue(e.getEventId());
                row.createCell(3).setCellValue(e.getRoundId());
                row.createCell(4).setCellValue(e.getCycleNumber());
                row.createCell(5).setCellValue(e.getParticipantName());
                row.createCell(6).setCellValue(e.getStudentId());
                row.createCell(7).setCellValue(e.getDepartment());
                row.createCell(8).setCellValue(e.getAcceptanceStatus().name());
                row.createCell(9).setCellValue(e.getRejectionReason() != null ? e.getRejectionReason() : "");
                row.createCell(10).setCellValue(e.getServerTimestampDisplay());
                row.createCell(11).setCellValue(String.valueOf(e.getServerEpochSeconds()));
                row.createCell(12).setCellValue(PrecisionTimestamp.formatNanosPadded(e.getServerNanos()));
            }
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to generate Excel report", ex);
        }
    }

    @Transactional(readOnly = true)
    public byte[] exportPdf(Long roundId) {
        List<BuzzerEvent> events = loadEventsForExport(roundId);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 24, 24, 28, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(15, 23, 42));
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 9, new Color(71, 85, 105));
            Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
            Font cellFont = FontFactory.getFont(FontFactory.COURIER, 7, new Color(15, 23, 42));

            doc.add(new Paragraph("BuzzerX — Official Competition Event Report", titleFont));
            doc.add(new Paragraph("Generated UTC: " + PrecisionTimestamp.now().displayString()
                    + " | Scope: " + (roundId != null ? "Round #" + roundId : "All Rounds")
                    + " | Note: Timestamps reflect authoritative server receive Instant (9-digit representation).", subFont));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[]{1.0f, 1.0f, 2.4f, 1.6f, 1.6f, 1.4f, 2.1f, 3.3f});
            table.setWidthPercentage(100);
            String[] cols = {"Ev#", "Seq#", "Participant", "Student ID", "Department", "Status", "Reason", "Server Timestamp (UTC)"};
            for (String c : cols) {
                PdfPCell cell = new PdfPCell(new Phrase(c, headFont));
                cell.setBackgroundColor(new Color(15, 23, 42));
                cell.setPadding(5);
                table.addCell(cell);
            }

            for (BuzzerEvent e : events) {
                addCell(table, String.valueOf(e.getEventSequence()), cellFont);
                addCell(table, e.getRoundPressSequence() != null ? "#" + e.getRoundPressSequence() : "-", cellFont);
                addCell(table, e.getParticipantName(), cellFont);
                addCell(table, e.getStudentId(), cellFont);
                addCell(table, e.getDepartment(), cellFont);
                addCell(table, e.getAcceptanceStatus().name(), cellFont);
                addCell(table, e.getRejectionReason() != null ? e.getRejectionReason() : "-", cellFont);
                addCell(table, e.getServerTimestampDisplay(), cellFont);
            }

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to generate PDF report", ex);
        }
    }

    private List<BuzzerEvent> loadEventsForExport(Long roundId) {
        if (roundId != null) {
            return eventRepository.findByRoundIdOrderByEventSequenceAsc(roundId);
        }
        return eventRepository.findAllByOrderByEventSequenceDesc(PageRequest.of(0, 5000)).getContent();
    }

    private void addCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setPadding(4);
        table.addCell(cell);
    }

    private String csvEscape(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
