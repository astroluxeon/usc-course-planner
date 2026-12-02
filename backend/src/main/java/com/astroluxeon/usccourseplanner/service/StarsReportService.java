package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.parser.STARSReportParser;
import com.astroluxeon.usccourseplanner.parser.StarsParseException;
import com.astroluxeon.usccourseplanner.parser.StarsPdfTextExtractor;
import com.astroluxeon.usccourseplanner.parser.StarsReport;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.util.Optional;
import java.util.UUID;

/**
 * Handles an uploaded STARS report: checks the file, pulls the text out of the PDF,
 * parses it, and fills in the course titles STARS truncated.
 *
 * A successful upload replaces the signed-in user's saved report and academic record.
 */
@Service
public class StarsReportService {

    private static final Logger log = LoggerFactory.getLogger(StarsReportService.class);

    /** A printed STARS report is a few hundred KB. Anything much larger isn't one. */
    public static final long MAX_UPLOAD_BYTES = 10L * 1024 * 1024;

    private final CourseRepository courses;
    private final CurrentUserService currentUser;
    private final AcademicRecordService records;

    public StarsReportService(CourseRepository courses, CurrentUserService currentUser, AcademicRecordService records) {
        this.courses = courses;
        this.currentUser = currentUser;
        this.records = records;
    }

    /**
     * @param bytes       the uploaded file's contents
     * @param originalName the client-supplied filename, used only for error messages
     * @return the parsed report, with catalog titles where the catalog has the course
     * @throws StarsParseException if the file can't be read as a STARS report
     */
    public StarsReport parseUpload(byte[] bytes, String originalName) {
        UUID userId = currentUser.requireUserId();
        if (bytes == null || bytes.length == 0) {
            throw new StarsParseException("That file was empty. Choose the STARS PDF and try again.");
        }
        if (bytes.length > MAX_UPLOAD_BYTES) {
            throw new StarsParseException("That file is "
                    + Math.round(bytes.length / (1024.0 * 1024.0)) + " MB. STARS reports are well under 10 MB.");
        }

        String text = StarsPdfTextExtractor.extract(bytes);
        StarsReport report = new STARSReportParser(new CatalogCourseTitleResolver(courses)).parse(text);

        log.info("Parsed STARS upload {} ({} bytes): {} courses, {} requirements, {} warnings",
                safeName(originalName), bytes.length, report.courses().size(),
                report.requirements().size(), report.warnings().size());
        return records.replace(userId, report);
    }

    public Optional<StarsReport> savedReport() {
        return records.findReport(currentUser.requireUserId());
    }

    /** Keeps a client-supplied filename out of the log as-is. */
    private static String safeName(String name) {
        if (name == null || name.isBlank()) return "(unnamed)";
        String trimmed = name.length() > 80 ? name.substring(0, 80) : name;
        return trimmed.replaceAll("[\\p{Cntrl}\\n\\r]", "_");
    }
}
