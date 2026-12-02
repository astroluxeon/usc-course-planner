package com.astroluxeon.usccourseplanner.parser;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The extractor's job is to fail clearly. A student who uploads the wrong thing
 * should get a sentence telling them what to do, not a stack trace, so these tests
 * are about the messages as much as the exception type.
 */
class StarsPdfTextExtractorTest {

    @Test
    void rejectsAnEmptyUpload() {
        assertThatThrownBy(() -> StarsPdfTextExtractor.extract(new byte[0]))
                .isInstanceOf(StarsParseException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> StarsPdfTextExtractor.extract(null))
                .isInstanceOf(StarsParseException.class);
    }

    /** A screenshot or a .docx renamed to .pdf has no PDF header. */
    @Test
    void rejectsAFileThatIsNotAPdf() {
        byte[] notAPdf = "PK\u0003\u0004 this is a zip, or a docx".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> StarsPdfTextExtractor.extract(notAPdf))
                .isInstanceOf(StarsParseException.class)
                .hasMessageContaining("isn't a PDF");
    }

    @Test
    void rejectsAPdfHeaderWithNothingBehindIt() {
        byte[] truncated = "%PDF-1.4\nbut the rest is missing".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> StarsPdfTextExtractor.extract(truncated))
                .isInstanceOf(StarsParseException.class)
                .hasMessageContaining("couldn't be opened");
    }
}
