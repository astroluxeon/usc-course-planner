package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.parser.StarsParseException;
import com.astroluxeon.usccourseplanner.parser.StarsReport;
import com.astroluxeon.usccourseplanner.service.StarsReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Handles STARS report uploads and academic record requests.
 *
 * POST /api/academic-record/stars
 *   multipart/form-data, one part named "file" holding the STARS PDF.
 *   200 -> the parsed report as JSON (see StarsReport)
 *   400 -> {"message": "..."} with something the student can act on
 *
 * The response is deliberately shaped for display: it carries the courses it read,
 * the requirement blocks, and a list of warnings, so a report that parses only
 * partly still shows the student what came through.
 */
@RestController
@RequestMapping("/api/academic-record")
public class AcademicRecordController {

    private static final Logger log = LoggerFactory.getLogger(AcademicRecordController.class);

    private final StarsReportService starsReportService;

    public AcademicRecordController(StarsReportService starsReportService) {
        this.starsReportService = starsReportService;
    }

    @PostMapping(path = "/stars", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public StarsReport uploadStarsReport(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new StarsParseException("No file was attached. Choose your STARS PDF and try again.");
        }
        try {
            return starsReportService.parseUpload(file.getBytes(), file.getOriginalFilename());
        } catch (IOException e) {
            throw new StarsParseException("The upload didn't finish. Check your connection and try again.", e);
        }
    }

    /** A message the student can act on, not a stack trace. */
    public record ErrorResponse(String message) {
    }

    @ExceptionHandler(StarsParseException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleParseFailure(StarsParseException e) {
        log.info("STARS upload rejected: {}", e.getMessage());
        return new ErrorResponse(e.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public ErrorResponse handleTooLarge(MaxUploadSizeExceededException e) {
        return new ErrorResponse("That file is too large. STARS reports are well under 10 MB.");
    }
}
