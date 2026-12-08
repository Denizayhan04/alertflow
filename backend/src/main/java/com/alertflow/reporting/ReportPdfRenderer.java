package com.alertflow.reporting;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.stereotype.Component;

import com.alertflow.common.error.Messages;
import com.alertflow.incident.IncidentActionService.TimelineItem;
import com.alertflow.reporting.ReportService.ActionView;
import com.alertflow.reporting.ReportService.IncidentInfo;
import com.alertflow.reporting.ReportService.ReportView;

/**
 * Yayımlanmış raporun PDF'i (FR-4.7.6, OR-8): A4, gömülü Noto Sans (regular ve bold). Metinler messages.properties'ten.
 */
@Component
class ReportPdfRenderer {

	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

	private static final float MARGIN = 50;

	private final Messages messages;

	ReportPdfRenderer(Messages messages) {
		this.messages = messages;
	}

	byte[] render(ReportView view) {
		try (PDDocument doc = new PDDocument()) {
			Writer w = new Writer(doc, font(doc, "NotoSans-Regular"), font(doc, "NotoSans-Bold"));
			IncidentInfo i = view.incident();
			w.text(m("report.pdf.title", i.displayNumber()), w.bold, 18, 8);
			w.text(i.serviceName() + ": " + i.title(), w.regular, 11, 12);

			w.heading(m("report.pdf.info"));
			w.table(new float[] { 0.35f, 0.65f }, null, List.of(
					row(m("report.pdf.service"), i.serviceName()),
					row(m("report.pdf.team"), nz(i.teamName())),
					row(m("report.pdf.severity"), m("severity." + i.severity().name())),
					row(m("report.pdf.alertCount"), String.valueOf(i.alertCount())),
					row(m("report.pdf.openedAt"), dateTime(i.openedAt())),
					row(m("report.pdf.acknowledgedAt"), dateTime(i.acknowledgedAt())
							+ (i.acknowledgedBy() == null ? "" : " (" + i.acknowledgedBy() + ")")),
					row(m("report.pdf.resolvedAt"), dateTime(i.resolvedAt())),
					row(m("report.pdf.mtta"), minutes(i.mttaMinutes())),
					row(m("report.pdf.mttr"), minutes(i.mttrMinutes()))));

			w.heading(m("report.pdf.timeline"));
			List<String[]> timeline = new ArrayList<>();
			for (TimelineItem t : i.timeline()) {
				timeline.add(row(dateTime(t.at()), t.description()));
			}
			w.table(new float[] { 0.22f, 0.78f }, null, timeline);

			w.heading(m("report.pdf.summary"));
			w.paragraph(view.summary());
			w.heading(m("report.pdf.rootCause"));
			w.paragraph(view.rootCause());
			w.heading(m("report.pdf.impact"));
			w.paragraph(view.impact());

			w.heading(m("report.pdf.actions"));
			List<String[]> actions = new ArrayList<>();
			int n = 1;
			for (ActionView a : view.actions()) {
				actions.add(new String[] { n++ + ". " + a.description(), nz(a.ownerName()),
						a.dueDate() == null ? "" : DATE.format(a.dueDate()) });
			}
			w.table(new float[] { 0.58f, 0.24f, 0.18f },
					new String[] { m("report.pdf.action"), m("report.pdf.owner"), m("report.pdf.dueDate") }, actions);

			w.space(10);
			w.text(m("report.pdf.publishedBy", nz(view.publishedBy()), dateTime(view.publishedAt())), w.regular, 9, 0);
			w.close();
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			doc.save(out);
			return out.toByteArray();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private String m(String key, Object... args) {
		return this.messages.get(key, args);
	}

	private static PDFont font(PDDocument doc, String name) throws IOException {
		try (InputStream in = ReportPdfRenderer.class.getResourceAsStream("/fonts/" + name + ".ttf")) {
			if (in == null) {
				throw new IOException("Yazı tipi bulunamadı: " + name);
			}
			return PDType0Font.load(doc, in);
		}
	}

	private static String[] row(String... cells) {
		return cells;
	}

	private static String nz(String text) {
		return text == null ? "-" : text;
	}

	private static String dateTime(OffsetDateTime time) {
		return time == null ? "-" : DATE_TIME.format(time);
	}

	private String minutes(Long value) {
		return value == null ? "-" : m("report.pdf.minutes", value);
	}

	/** Basit satır düzeni: sözcük kaydırma, sayfa taşması, kenarlıklı tablo. */
	private static final class Writer {

		private final PDDocument doc;

		final PDFont regular;

		final PDFont bold;

		private final float width;

		private PDPageContentStream out;

		private float y;

		Writer(PDDocument doc, PDFont regular, PDFont bold) throws IOException {
			this.doc = doc;
			this.regular = regular;
			this.bold = bold;
			this.width = PDRectangle.A4.getWidth() - 2 * MARGIN;
			newPage();
		}

		private void newPage() throws IOException {
			if (this.out != null) {
				this.out.close();
			}
			PDPage page = new PDPage(PDRectangle.A4);
			this.doc.addPage(page);
			this.out = new PDPageContentStream(this.doc, page);
			this.y = PDRectangle.A4.getHeight() - MARGIN;
		}

		private void ensure(float height) throws IOException {
			if (this.y - height < MARGIN) {
				newPage();
			}
		}

		void space(float h) {
			this.y -= h;
		}

		void heading(String text) throws IOException {
			space(10);
			text(text, this.bold, 12, 4);
		}

		void paragraph(String text) throws IOException {
			for (String line : wrap(text == null ? "-" : text, this.regular, 10, this.width)) {
				text(line, this.regular, 10, 0);
			}
		}

		void text(String text, PDFont font, float size, float after) throws IOException {
			for (String line : wrap(text, font, size, this.width)) {
				float lineHeight = size * 1.4f;
				ensure(lineHeight);
				this.y -= lineHeight;
				write(line, font, size, MARGIN, this.y + size * 0.3f);
			}
			this.y -= after;
		}

		void table(float[] ratios, String[] header, List<String[]> rows) throws IOException {
			if (header != null) {
				row(ratios, header, this.bold);
			}
			for (String[] r : rows) {
				row(ratios, r, this.regular);
			}
		}

		private void row(float[] ratios, String[] cells, PDFont font) throws IOException {
			float size = 9;
			float lineHeight = size * 1.35f;
			float pad = 4;
			List<List<String>> wrapped = new ArrayList<>();
			int lines = 1;
			for (int c = 0; c < ratios.length; c++) {
				List<String> l = wrap(c < cells.length ? cells[c] : "", font, size, this.width * ratios[c] - 2 * pad);
				wrapped.add(l);
				lines = Math.max(lines, l.size());
			}
			float height = lines * lineHeight + 2 * pad;
			ensure(height);
			float x = MARGIN;
			for (int c = 0; c < ratios.length; c++) {
				float w = this.width * ratios[c];
				this.out.addRect(x, this.y - height, w, height);
				this.out.setLineWidth(0.5f);
				this.out.stroke();
				float ty = this.y - pad - size;
				for (String line : wrapped.get(c)) {
					write(line, font, size, x + pad, ty);
					ty -= lineHeight;
				}
				x += w;
			}
			this.y -= height;
		}

		private void write(String text, PDFont font, float size, float x, float y) throws IOException {
			this.out.beginText();
			this.out.setFont(font, size);
			this.out.newLineAtOffset(x, y);
			this.out.showText(text);
			this.out.endText();
		}

		void close() throws IOException {
			this.out.close();
		}

		private static List<String> wrap(String text, PDFont font, float size, float maxWidth) throws IOException {
			List<String> result = new ArrayList<>();
			String clean = text == null ? "" : text.replace('\t', ' ').replace("\r", "");
			for (String paragraph : clean.split("\n", -1)) {
				StringBuilder line = new StringBuilder();
				for (String word : paragraph.split(" ")) {
					String candidate = line.isEmpty() ? word : line + " " + word;
					if (width(candidate, font, size) <= maxWidth) {
						line.setLength(0);
						line.append(candidate);
						continue;
					}
					if (!line.isEmpty()) {
						result.add(line.toString());
						line.setLength(0);
					}
					// Tek sözcük satırdan uzunsa karakter karakter böl.
					for (char ch : word.toCharArray()) {
						if (width(line.toString() + ch, font, size) > maxWidth && !line.isEmpty()) {
							result.add(line.toString());
							line.setLength(0);
						}
						line.append(ch);
					}
				}
				result.add(line.toString());
			}
			return result;
		}

		private static float width(String text, PDFont font, float size) throws IOException {
			return font.getStringWidth(text) / 1000 * size;
		}

	}

}
