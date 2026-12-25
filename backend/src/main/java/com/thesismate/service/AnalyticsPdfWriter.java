package com.thesismate.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import com.thesismate.dto.AnalyticsDtos.AnalyticsView;
import com.thesismate.dto.AnalyticsDtos.Totals;
import com.thesismate.model.Track;

/** F20: writes the analytics of one semester as an A4 PDF with the same sections as the page. */
@Component
public class AnalyticsPdfWriter {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final Color HEADER = new Color(226, 232, 240);
    private static final Color LINE = new Color(203, 213, 225);

    private final Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
    private final Font heading = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
    private final Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private final Font normal = FontFactory.getFont(FontFactory.HELVETICA, 9);

    public byte[] write(AnalyticsView view) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 40, 40, 40, 40);
        PdfWriter.getInstance(document, out);
        document.addTitle("ThesisMate coordination report, " + view.semester());
        document.open();
        document.add(new Paragraph("ThesisMate coordination report", title));
        document.add(new Paragraph(view.semester() + ", generated on " + view.generatedAt().format(TIME), normal));

        Totals t = view.totals();
        section(document, "Overview", new float[] {1, 1, 1, 1, 1}, 0,
                List.of("Active groups", "Students", "Groups without supervisor", "Overdue milestones", "Average completion"),
                List.of(List.of(num(t.activeGroups()), num(t.students()), num(t.unmatchedGroups()),
                        num(t.overdueMilestones()), percent(t.averageCompletion()))), "");
        section(document, "Supervisor workload", new float[] {4, 1.2f, 1.2f, 1.2f, 1.4f}, 1,
                List.of("Supervisor", "Used", "Capacity", "Load", "Completed"),
                view.workload().stream().map(w -> List.of(w.supervisorName(), num(w.usedSlots()), num(w.capacity()),
                        percent(w.usedPercent()), num(w.completedGroups()))).toList(),
                "No supervisor has set a capacity for this semester.");
        section(document, "Groups without a supervisor", new float[] {1, 1.6f, 5, 1.8f, 1.6f}, 3,
                List.of("Group", "Track", "Members", "Created", "Open requests"),
                view.unmatched().stream().map(u -> List.of(num(u.groupId()), track(u.track()),
                        String.join(", ", u.memberNames()), u.createdOn().format(DAY), num(u.openRequests()))).toList(),
                "Every active group has a supervisor.");
        section(document, "Approval rates", new float[] {4, 1.3f, 1.3f, 1.3f, 1.3f}, 1,
                List.of("Decision", "Approved", "Declined", "Waiting", "Rate"),
                view.approvals().stream().map(a -> List.of(a.label(), num(a.approved()), num(a.declined()),
                        num(a.waiting()), percent(a.ratePercent()))).toList(), "");
        section(document, "Progress per track", new float[] {1.8f, 1.2f, 1.5f, 1.8f, 1.6f, 1.4f, 1.4f, 1.2f}, 1,
                List.of("Track", "Groups", "Supervised", "Completion", "Overdue milestones", "Passed P1", "Passed P2",
                        "Passed final"),
                view.tracks().stream().map(r -> List.of(track(r.track()), num(r.groups()), num(r.matchedGroups()),
                        percent(r.averageCompletion()), num(r.overdueMilestones()), num(r.passedPreThesis1()),
                        num(r.passedPreThesis2()), num(r.passedFinal()))).toList(), "");
        section(document, "Overdue milestones", new float[] {1, 1.6f, 5, 1.8f, 1.6f}, 3,
                List.of("Group", "Track", "Milestone", "Due", "Days late"),
                view.overdue().stream().map(o -> List.of(num(o.groupId()), track(o.track()), o.milestone(),
                        o.dueDate().format(DAY), num(o.daysOverdue()))).toList(), "No milestone is overdue.");
        document.close();
        return out.toByteArray();
    }

    /**
     * One titled table. The title is a header row, so it stays with its table and repeats on every page.
     * The first textColumns columns are left aligned, the numbers after them right aligned.
     */
    private void section(Document document, String name, float[] widths, int textColumns, List<String> headers,
                         List<List<String>> rows, String whenEmpty) {
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setSpacingBefore(16);
        table.addCell(fullWidth(name, heading, widths.length));
        if (rows.isEmpty()) {
            table.addCell(fullWidth(whenEmpty, normal, widths.length));
            document.add(table);
            return;
        }
        table.setHeaderRows(2);
        for (int i = 0; i < headers.size(); i++) {
            table.addCell(cell(headers.get(i), bold, i < textColumns, HEADER));
        }
        for (List<String> row : rows) {
            for (int i = 0; i < row.size(); i++) {
                table.addCell(cell(row.get(i), normal, i < textColumns, null));
            }
        }
        document.add(table);
    }

    private static PdfPCell fullWidth(String text, Font font, int columns) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setColspan(columns);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingLeft(0);
        cell.setPaddingBottom(6);
        return cell;
    }

    private static PdfPCell cell(String text, Font font, boolean left, Color background) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(left ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
        cell.setPadding(4);
        cell.setBorderColor(LINE);
        cell.setBackgroundColor(background);
        return cell;
    }

    private static String num(Number n) {
        return String.valueOf(n);
    }

    private static String percent(Integer value) {
        return value == null ? "n/a" : value + "%";
    }

    private static String track(Track track) {
        return track.name().charAt(0) + track.name().substring(1).toLowerCase(Locale.ENGLISH);
    }
}
