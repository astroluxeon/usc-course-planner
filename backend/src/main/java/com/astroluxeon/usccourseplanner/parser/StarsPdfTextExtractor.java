package com.astroluxeon.usccourseplanner.parser;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;

/**
 * Turns an uploaded STARS PDF into plain text for {@link STARSReportParser}.
 *
 * Students save their report with the browser's "Print Report" button, so what we
 * get is a print-to-PDF of the STARS web page: a real text layer, one row per line,
 * columns separated by runs of spaces. We keep position sorting on so rows don't
 * interleave, and the parser collapses the space runs itself.
 *
 * A scan or photo of a report has no text layer. That comes back as (almost) no
 * text, which we report as a parse error rather than an empty record.
 */
public final class StarsPdfTextExtractor {

    /** Guards against a huge or malicious upload turning into a giant string. */
    private static final int MAX_PAGES = 40;

    /** Below this many characters there is no usable text layer. */
    private static final int MIN_TEXT_LENGTH = 200;

    private StarsPdfTextExtractor() {
    }

    /**
     * @param pdf the raw bytes of the uploaded file
     * @return the document's text, with "\r\n" normalized to "\n"
     * @throws StarsParseException if the bytes aren't a readable, unencrypted PDF
     *                             with a text layer
     */
    public static String extract(byte[] pdf) {
        if (pdf == null || pdf.length == 0) {
            throw new StarsParseException("The uploaded file is empty.");
        }
        if (!looksLikePdf(pdf)) {
            throw new StarsParseException(
                    "That file isn't a PDF. Use the \"Print Report\" button in STARS and save it as a PDF.");
        }

        try (PDDocument document = Loader.loadPDF(pdf)) {
            int pages = document.getNumberOfPages();
            if (pages == 0) {
                throw new StarsParseException("That PDF has no pages.");
            }
            if (pages > MAX_PAGES) {
                throw new StarsParseException("That PDF has " + pages
                        + " pages. A STARS report is usually under 10, so this looks like a different document.");
            }

            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            stripper.setLineSeparator("\n");
            String text = stripper.getText(document).replace("\r\n", "\n").replace('\r', '\n');

            if (text.strip().length() < MIN_TEXT_LENGTH) {
                throw new StarsParseException(
                        "We couldn't read any text in that PDF. If it's a scan or a screenshot, "
                        + "save the report again from STARS with \"Print Report\".");
            }
            return text;
        } catch (InvalidPasswordException e) {
            throw new StarsParseException("That PDF is password protected. Remove the password and upload it again.", e);
        } catch (IOException e) {
            throw new StarsParseException("That PDF couldn't be opened. It may be damaged or incomplete.", e);
        }
    }

    /** PDFs start with "%PDF-". Catches a .docx or an image renamed to .pdf. */
    private static boolean looksLikePdf(byte[] bytes) {
        if (bytes.length < 5) return false;
        return bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
    }
}
