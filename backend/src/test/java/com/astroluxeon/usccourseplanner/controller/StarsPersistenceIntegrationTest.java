package com.astroluxeon.usccourseplanner.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.Requirement;
import com.astroluxeon.usccourseplanner.model.Tag;
import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.parser.STARSReportParser;
import com.astroluxeon.usccourseplanner.parser.StarsReport;
import com.astroluxeon.usccourseplanner.repository.AcademicRecordRepository;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.TagRepository;
import com.astroluxeon.usccourseplanner.service.AcademicRecordService;
import com.astroluxeon.usccourseplanner.service.DatabasePlanningInputSource;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/** Real PDF extraction, session/CSRF, JPA, Flyway, and planner input; optional disposable MySQL override. */
@SpringBootTest(properties = {
        "spring.datasource.url=${STARS_TEST_DATABASE_URL:jdbc:h2:mem:stars_persistence;DB_CLOSE_DELAY=-1}",
        "spring.datasource.username=${STARS_TEST_DATABASE_USER:sa}",
        "spring.datasource.password=${STARS_TEST_DATABASE_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.open-in-view=false",
        "catalog.load-on-startup=true"
})
@AutoConfigureMockMvc
class StarsPersistenceIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AcademicRecordRepository records;
    @Autowired CourseRepository courses;
    @Autowired TagRepository tags;
    @Autowired AcademicRecordService service;
    @Autowired DatabasePlanningInputSource planning;
    @Autowired PlatformTransactionManager transactions;

    private record Client(UUID id, MockHttpSession session, Cookie csrf) {
        AbstractMockHttpServletRequestBuilder<?> request(AbstractMockHttpServletRequestBuilder<?> builder) {
            return builder.session(session).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
        }
    }

    private Client register() throws Exception {
        Cookie csrf = cookie(mvc.perform(get("/api/auth/csrf")).andReturn());
        MvcResult result = mvc.perform(post("/api/auth/register").cookie(csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + UUID.randomUUID() + "@usc.edu\",\"password\":\"Fight-on-123!\"}"))
                .andExpect(status().isCreated()).andReturn();
        return new Client(UUID.fromString(json.readTree(result.getResponse().getContentAsString()).get("id").asText()),
                (MockHttpSession) result.getRequest().getSession(false), cookie(result));
    }

    private static Cookie cookie(MvcResult result) {
        Cookie token = null;
        for (Cookie cookie : result.getResponse().getCookies()) {
            if (cookie.getName().equals("XSRF-TOKEN") && !cookie.getValue().isBlank()) token = cookie;
        }
        if (token == null) throw new AssertionError("Missing CSRF cookie");
        return token;
    }

    private static String fixture() throws Exception {
        return new ClassPathResource("stars/sample-report.txt").getContentAsString(StandardCharsets.UTF_8);
    }

    /** A synthetic PDF generated from the invented text fixture; no student document is used. */
    private static MockMultipartFile pdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            String[] lines = text.split("\\R");
            for (int offset = 0; offset < lines.length; offset += 60) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.COURIER), 6);
                    content.setLeading(10);
                    content.newLineAtOffset(20, 760);
                    for (int i = offset; i < Math.min(offset + 60, lines.length); i++) {
                        content.showText(lines[i]);
                        content.newLine();
                    }
                    content.endText();
                }
            }
            doc.save(bytes);
            return new MockMultipartFile("file", "synthetic-stars.pdf", "application/pdf", bytes.toByteArray());
        }
    }

    private StarsReport upload(Client client, String text) throws Exception {
        MvcResult result = mvc.perform(client.request(multipart("/api/academic-record/stars").file(pdf(text))))
                .andExpect(status().isOk()).andReturn();
        return json.readValue(result.getResponse().getContentAsString(), StarsReport.class);
    }

    private void inspect(Client client, Consumer<AcademicRecord> assertions) {
        new TransactionTemplate(transactions).executeWithoutResult(tx ->
                assertions.accept(records.findByUserId(client.id()).orElseThrow()));
    }

    private static StarsReport report(List<StarsReport.Course> courses, List<StarsReport.Requirement> requirements)
            throws Exception {
        StarsReport template = new STARSReportParser().parse(fixture());
        return new StarsReport(template.student(), template.units(), courses, requirements, List.of());
    }

    private static StarsReport.Course attempt(String code, String grade, CourseStatus status, double units, int year) {
        return new StarsReport.Course(code, code, "Test title", StarsReport.TitleSource.STARS, units, grade, null,
                status, Term.FALL, year, year + "3", Set.of(), !code.startsWith("AP"));
    }

    private static StarsReport.SubRequirement sub(int number, String needs, String raw, String... options) {
        return new StarsReport.SubRequirement(number, "-", "Test requirement " + number, List.of(), needs,
                raw, List.of(options));
    }

    private void catalogCourse(String code) {
        if (courses.existsById(code)) return;
        Course course = new Course(code);
        course.setTitle("Synthetic course");
        course.setUnits(4);
        course.setDepartment(code.split(" ")[0]);
        courses.saveAndFlush(course);
    }

    @Test
    void uploadsPdfSavesJpaRecordAndReloadsReportWithoutAStudentId() throws Exception {
        Client client = register();
        StarsReport saved = upload(client, fixture());
        assertThat(saved.courses()).hasSize(9);
        MvcResult loaded = mvc.perform(client.request(get("/api/academic-record/stars")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.student.name").value("Testy Trojan")).andReturn();
        assertThat(json.readValue(loaded.getResponse().getContentAsString(), StarsReport.class)).isEqualTo(saved);
        inspect(client, record -> {
            assertThat(record.getMajor()).isEqualTo(saved.student().major());
            assertThat(record.getMinor()).isEqualTo("Mathematics");
            assertThat(record.getCourses()).hasSize(9);
            assertThat(record.getCompletedCourseIds()).contains("CSCI 104L");
            assertThat(record.getInProgressCourseIds()).contains("CSCI 201", "EE 364");
            assertThat(record.getTransferredCourseIds()).contains("AP68:COMP");
            assertThat(record.getRequired()).hasSize(4);
            assertThat(record.getStarsReport()).doesNotContain("0000000000", "ID#");
        });
        assertThat(planning.load(client.id()).completedCourseIds()).contains("CSCI 104L");
        mvc.perform(client.request(post("/api/plans/generate")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTerm\":20271,\"numTerms\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.terms").isArray());
    }

    @Test
    void reuploadUpdatesExistingRowsAndRemovesStaleCoursesAndRequirements() throws Exception {
        Client client = register();
        upload(client, fixture());
        Long id = records.findByUserId(client.id()).orElseThrow().getId();
        StarsReport replacement = report(List.of(attempt("CSCI 201", "B", CourseStatus.COMPLETED, 4, 2026)),
                List.of(new StarsReport.Requirement("NO", "MAJOR REQUIREMENTS", List.of(sub(1, "2 COURSES",
                        "CSCI270 CSCI310", "CSCI 270", "CSCI 310")))));
        service.replace(client.id(), replacement);
        service.replace(client.id(), replacement);
        inspect(client, record -> {
            assertThat(record.getId()).isEqualTo(id);
            assertThat(record.getCourses()).extracting(RecordCourse::getCourseId).containsExactly("CSCI 201");
            assertThat(record.hasCompleted("CSCI 201")).isTrue();
            assertThat(record.getRequired()).hasSize(1);
            assertThat(record.getRequired().getFirst().getCoursesNeeded()).isEqualTo(2);
            assertThat(record.getRequired().getFirst().getCourseOptions()).containsExactly("CSCI 270", "CSCI 310");
        });
        assertThat(service.findReport(client.id())).contains(replacement);
    }

    @Test
    void rejectedUploadPreservesPreviousRecordAndReport() throws Exception {
        Client client = register();
        StarsReport saved = upload(client, fixture());
        mvc.perform(client.request(multipart("/api/academic-record/stars").file(new MockMultipartFile(
                        "file", "bad.pdf", "application/pdf", "bad data".getBytes(StandardCharsets.UTF_8)))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        assertThat(service.findReport(client.id())).contains(saved);
        inspect(client, record -> assertThat(record.getCourses()).hasSize(9));
    }

    @Test
    void scopesUploadsAndReadsToTheSessionAndEnforcesCsrf() throws Exception {
        Client alice = register();
        Client bob = register();
        mvc.perform(get("/api/academic-record/stars")).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/academic-record/stars").file(pdf(fixture()))
                        .cookie(alice.csrf()).header("X-XSRF-TOKEN", alice.csrf().getValue()))
                .andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/academic-record/stars").file(pdf(fixture())).session(alice.session()))
                .andExpect(status().isForbidden());
        StarsReport saved = upload(alice, fixture());
        mvc.perform(bob.request(get("/api/academic-record/stars").param("userId", alice.id().toString())))
                .andExpect(status().isNoContent());
        mvc.perform(bob.request(multipart("/api/academic-record/stars").file(pdf(fixture()))
                        .param("userId", alice.id().toString())))
                .andExpect(status().isOk());
        assertThat(service.findReport(alice.id())).contains(saved);
        assertThat(records.findByUserId(bob.id())).isPresent();
    }

    @Test
    void mapsCanonicalCreditWithoutLosingAttemptsTransfersOrFractionalUnits() throws Exception {
        Client client = register();
        catalogCourse("PHYS 151Lg");
        catalogCourse("MATH 500A");
        catalogCourse("MATH 500B");
        StarsReport input = report(List.of(
                attempt("PHYS 151", "A", CourseStatus.COMPLETED, 4, 2025),
                attempt("PHYS 151", "RG", CourseStatus.INPROGRESS, 4, 2026),
                attempt("AP68:COMP", "TR", CourseStatus.TRANSFERRED, 0.5, 2024),
                attempt("WRIT 150", "F", CourseStatus.COMPLETED, 4, 2025),
                attempt("WRIT 150", "W", CourseStatus.COMPLETED, 4, 2026),
                attempt("MATH 500", "B", CourseStatus.COMPLETED, 2, 2025)), List.of());
        StarsReport saved = service.replace(client.id(), input);
        assertThat(saved.courses()).hasSize(6);
        assertThat(saved.warnings()).anyMatch(w -> w.contains("2 non-credit"));
        inspect(client, record -> {
            assertThat(record.getCourses()).hasSize(3);
            assertThat(record.getCompletedCourseIds()).containsExactlyInAnyOrder("PHYS 151Lg", "MATH 500");
            assertThat(record.findCourse("PHYS 151Lg").orElseThrow().getTermYear()).isEqualTo(2025);
            assertThat(record.findCourse("AP68:COMP").orElseThrow().getUnits()).isEqualByComparingTo("0.5");
            assertThat(record.findCourse("WRIT 150")).isEmpty();
        });
    }

    @Test
    void mapsCountsUnitsGeTagsAndRangesAndPreservesUnresolvedObligations() throws Exception {
        Client client = register();
        if (tags.findByName("GE-B").isEmpty()) tags.saveAndFlush(new Tag("GE-B"));
        catalogCourse("MATH 401");
        catalogCourse("MATH 402");
        StarsReport input = report(List.of(attempt("CSCI 103L", "A", CourseStatus.COMPLETED, 4, 2025)), List.of(
                new StarsReport.Requirement("NO", "GENERAL EDUCATION", List.of(sub(1, "2 COURSES", "CATEGORY GE-B"))),
                new StarsReport.Requirement("NO", "MAJOR REQUIREMENTS", List.of(sub(2, "8.00 UNITS",
                        "CSCI201 CSCI310", "CSCI 201", "CSCI 310"))),
                new StarsReport.Requirement("NO", "MINOR REQUIREMENTS", List.of(sub(3, "12.00 UNITS", "MATH400 TO MATH499"))),
                new StarsReport.Requirement("NO", "ELECTIVES", List.of(sub(4, "1 SUB-GROUP", "CSCI201", "CSCI 201"))),
                new StarsReport.Requirement("OK", "SATISFIED", List.of(sub(5, "1 COURSE", "CSCI201", "CSCI 201")))));
        StarsReport saved = service.replace(client.id(), input);
        assertThat(saved.warnings()).anyMatch(w -> w.contains("Planner needs review"));
        inspect(client, record -> {
            assertThat(record.getRequired()).hasSize(4);
            Requirement ge = record.getRequired().get(0);
            assertThat(ge.getRequirementType()).isEqualTo(RequirementType.GE);
            assertThat(ge.getCoursesNeeded()).isEqualTo(2);
            assertThat(ge.getTag().getName()).isEqualTo("GE-B");
            assertThat(record.getRequired().get(1).getUnitsNeeded()).isEqualByComparingTo("8");
            assertThat(record.getRequired().get(2).getCourseOptions()).containsExactly("MATH 401", "MATH 402");
            assertThat(record.getRequired().get(3).getCourseOptions()).isEmpty();
        });
        assertThat(planning.load(client.id()).requirements().get(1).unitsNeeded()).isEqualTo(8.0);
    }

    @Test
    void laterDatabaseFailureRollsBackTheEntireReplacement() throws Exception {
        Client client = register();
        StarsReport original = upload(client, fixture());
        StarsReport invalid = report(List.of(attempt("CSCI 201", "A", CourseStatus.COMPLETED, 10000, 2026)), List.of());
        assertThatThrownBy(() -> service.replace(client.id(), invalid)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(service.findReport(client.id())).contains(original);
        inspect(client, record -> {
            assertThat(record.getCourses()).hasSize(9);
            assertThat(record.getRequired()).hasSize(4);
            assertThat(record.findCourse("CSCI 201").orElseThrow().getCourseStatus()).isEqualTo(CourseStatus.INPROGRESS);
        });
    }

    @Test
    void simultaneousFirstUploadsProduceOneConsistentRecord() throws Exception {
        Client client = register();
        StarsReport first = report(List.of(attempt("CSCI 103L", "A", CourseStatus.COMPLETED, 4, 2025)), List.of());
        StarsReport second = report(List.of(attempt("CSCI 104L", "A", CourseStatus.COMPLETED, 4, 2026)), List.of());
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<?> a = CompletableFuture.runAsync(() -> replaceAfter(start, client.id(), first));
        CompletableFuture<?> b = CompletableFuture.runAsync(() -> replaceAfter(start, client.id(), second));
        start.countDown();
        CompletableFuture.allOf(a, b).get(20, TimeUnit.SECONDS);
        StarsReport saved = service.findReport(client.id()).orElseThrow();
        inspect(client, record -> assertThat(record.getCourses()).extracting(RecordCourse::getCourseId)
                .containsExactly(saved.courses().getFirst().code()));
        assertThat(records.findAll().stream().filter(r -> r.getUserId().equals(client.id()))).hasSize(1);
    }

    private void replaceAfter(CountDownLatch start, UUID userId, StarsReport report) {
        try {
            if (!start.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for concurrent upload");
            service.replace(userId, report);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    @Test
    void existingRecordWithoutSnapshotCanBeReplacedWithoutChangingItsId() throws Exception {
        Client client = register();
        AcademicRecord legacy = records.saveAndFlush(new AcademicRecord(client.id()));
        mvc.perform(client.request(get("/api/academic-record/stars"))).andExpect(status().isNoContent());
        upload(client, fixture());
        assertThat(records.findByUserId(client.id()).orElseThrow().getId()).isEqualTo(legacy.getId());
    }
}
