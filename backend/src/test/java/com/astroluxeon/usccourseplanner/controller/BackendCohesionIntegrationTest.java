package com.astroluxeon.usccourseplanner.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.astroluxeon.usccourseplanner.model.*;
import com.astroluxeon.usccourseplanner.model.enums.*;
import com.astroluxeon.usccourseplanner.repository.*;
import com.astroluxeon.usccourseplanner.service.CourseDataService;
import com.astroluxeon.usccourseplanner.service.DatabasePlanningInputSource;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Cross-feature API workflows using real security, migrations, catalog, academic records, and plan persistence. */
@SpringBootTest(properties = {
        "spring.datasource.url=${COHESION_TEST_DATABASE_URL:jdbc:h2:mem:backend_cohesion;DB_CLOSE_DELAY=-1}",
        "spring.datasource.username=${COHESION_TEST_DATABASE_USER:sa}",
        "spring.datasource.password=${COHESION_TEST_DATABASE_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=validate", "catalog.load-on-startup=true"
})
@AutoConfigureMockMvc
class BackendCohesionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CourseRepository courses;
    @Autowired PlanRepository plans;
    @Autowired AcademicRecordRepository records;
    @Autowired CourseDataService imports;
    @Autowired DatabasePlanningInputSource planning;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    private void psychologyWithLab() {
        if (courses.existsById("PSYC 100LG")) return;
        Course course = new Course("PSYC 100LG");
        course.setTitle("Introduction to Psychology"); course.setUnits(4); course.setDepartment("PSYC");
        Section lecture = new Section(910101); lecture.setType(SectionType.LECTURE);
        lecture.setTerm(Term.SPRING); lecture.setYear(2027);
        lecture.addMeetingTime(new MeetingTime(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(11, 0), "Test"));
        Section lab = new Section(910102); lab.setType(SectionType.LAB); lab.setTerm(Term.SPRING); lab.setYear(2027);
        lab.addMeetingTime(new MeetingTime(DayOfWeek.TUESDAY, LocalTime.of(10, 0), LocalTime.of(11, 0), "Test"));
        course.addSection(lecture); course.addSection(lab); courses.saveAndFlush(course);
    }

    @Test
    void legacyMixedCaseCreditIsRecognizedAndReuploadDoesNotDuplicateItsDatabaseKey() throws Exception {
        psychologyWithLab();
        Client student = register();
        AcademicRecord legacy = new AcademicRecord(student.id());
        legacy.setCourses(List.of(new RecordCourse("PSYC 100Lg", CourseStatus.COMPLETED)));
        Long id = records.saveAndFlush(legacy).getId();
        mvc.perform(student.request(get("/api/academic-record/eligibility").param("courseId", "PSYC 100LG")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recordedStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.eligible").value(false));
        assertThat(planning.load(student.id()).completedCourseIds()).contains("PSYC 100LG");
        upload(student);
        upload(student);
        assertThat(records.findByUserId(student.id()).orElseThrow().getId()).isEqualTo(id);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM record_courses WHERE record_id = ? AND UPPER(course_code) = ?",
                Integer.class, id, "PSYC 100LG")).isEqualTo(1);
        mvc.perform(student.request(post("/api/plans/check")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courses\":[{\"courseId\":\"PSYC 100LG\",\"sections\":[{\"sectionId\":\"910101\"},{\"sectionId\":\"910102\"}]}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.issues[?(@.kind == 'ALREADY_RECORDED')]").isNotEmpty());
        Client fresh = register(); upload(fresh);
        mvc.perform(fresh.request(get("/api/academic-record"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.courses[?(@.courseId == 'PSYC 100LG')].status").value("COMPLETED"));
    }

    @Test
    void incompleteSectionBundlesRemainDraftsUntilEveryComponentIsSelected() throws Exception {
        psychologyWithLab();
        Client student = register(); records.saveAndFlush(new AcademicRecord(student.id()));
        long id = save(student, saveBody("Incomplete psychology", List.of(910101), false));
        mvc.perform(student.request(get("/api/plans/" + id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.check.valid").value(false))
                .andExpect(jsonPath("$.check.issues[?(@.kind == 'MISSING_SECTION_COMPONENT')].message")
                        .value(org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.containsString("LAB"))));
        mvc.perform(student.request(put("/api/plans/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody("Complete psychology", List.of(910101, 910102), false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.check.valid").value(true));
        mvc.perform(student.request(delete("/api/plans/" + id + "/sections/910102")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.check.valid").value(false))
                .andExpect(jsonPath("$.check.issues[?(@.kind == 'MISSING_SECTION_COMPONENT')]").isNotEmpty());
    }

    @Test
    void onlyOnePublishedCurrentOrNextSemesterCanBeGeneratedOrSaved() throws Exception {
        Client student = register(); records.saveAndFlush(new AcademicRecord(student.id()));
        Course farFuture = new Course("TEST 909"); farFuture.setTitle("Future course"); farFuture.setUnits(4);
        Section future = new Section(910401); future.setType(SectionType.LECTURE); future.setTerm(Term.FALL); future.setYear(2027);
        farFuture.addSection(future); courses.saveAndFlush(farFuture);
        mvc.perform(get("/api/courses/terms")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].termCode").value(20271));
        mvc.perform(student.request(post("/api/plans/generate")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTerm\":20271,\"numTerms\":2}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("one published semester")));
        mvc.perform(student.request(post("/api/plans/generate")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTerm\":20273}"))
                .andExpect(status().isBadRequest());
        mvc.perform(student.request(post("/api/plans")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Future\",\"term\":\"FALL\",\"year\":2027,\"sectionIds\":[910401]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/courses/TEST 909/sections").param("term", "FALL").param("year", "2027"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/courses/TEST 909")).andExpect(status().isOk()).andExpect(jsonPath("$.sections").isEmpty());
        mvc.perform(student.request(post("/api/plans/generate")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTerm\":20271}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.terms.length()").value(1));
    }

    @Test
    void historicalPlansAreRetainedButAreNotOfferedAsCurrentSchedulePreviews() throws Exception {
        Client student = register();
        Plan old = plans.saveAndFlush(new Plan(student.id(), "Past semester", Term.FALL, 2025));
        mvc.perform(student.request(get("/api/plans"))).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(student.request(get("/api/plans/current"))).andExpect(status().isNoContent());
        mvc.perform(student.request(get("/api/plans/" + old.getId()))).andExpect(status().isBadRequest());
        assertThat(plans.findById(old.getId())).isPresent();
        mvc.perform(student.request(delete("/api/plans/" + old.getId()))).andExpect(status().isNoContent());
    }

    private record Client(UUID id, MockHttpSession session, Cookie csrf) {
        AbstractMockHttpServletRequestBuilder<?> request(AbstractMockHttpServletRequestBuilder<?> request) {
            return request.session(session).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
        }
    }

    private static Cookie token(MvcResult result) {
        Cookie token = null;
        for (Cookie c : result.getResponse().getCookies()) {
            if (c.getName().equals("XSRF-TOKEN") && !c.getValue().isBlank()) token = c;
        }
        assertThat(token).isNotNull();
        return token;
    }

    private Client register() throws Exception {
        Cookie csrf = token(mvc.perform(get("/api/auth/csrf")).andReturn());
        MvcResult created = mvc.perform(post("/api/auth/register").cookie(csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + UUID.randomUUID() + "@usc.edu\",\"password\":\"Fight-on-123!\"}"))
                .andExpect(status().isCreated()).andReturn();
        return new Client(UUID.fromString(body(created).get("id").asText()),
                (MockHttpSession) created.getRequest().getSession(false), token(created));
    }

    private JsonNode body(MvcResult result) { return json.readTree(result.getResponse().getContentAsByteArray()); }

    private void upload(Client client) throws Exception {
        String text = new ClassPathResource("stars/sample-report.txt").getContentAsString(StandardCharsets.UTF_8);
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(); doc.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
                content.beginText(); content.setFont(new PDType1Font(Standard14Fonts.FontName.COURIER), 4);
                content.setLeading(7); content.newLineAtOffset(10, 770);
                for (String line : text.split("\\R")) { content.showText(line); content.newLine(); }
                content.endText();
            }
            doc.save(out);
            mvc.perform(client.request(multipart("/api/academic-record/stars").file(
                            new MockMultipartFile("file", "synthetic.pdf", "application/pdf", out.toByteArray()))))
                    .andExpect(status().isOk());
        }
    }

    private String saveBody(String name, List<Integer> ids, boolean reviewed) {
        return json.writeValueAsString(java.util.Map.of("name", name, "term", "SPRING", "year", 2027,
                "sectionIds", ids, "reviewed", reviewed));
    }

    private long save(Client client, String body) throws Exception {
        MvcResult result = mvc.perform(client.request(post("/api/plans")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(header().exists("Location")).andReturn();
        return body(result).get("id").asLong();
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "COHESION_TEST_DATABASE_URL", matches = "jdbc:mysql:.*")
    void mysqlPersistsUtcAuditTimestampsAndOrdersRecentlyEditedPlans() throws Exception {
        assertThat(jdbc.queryForObject("SELECT @@session.time_zone", String.class)).isEqualTo("+00:00");
        Client student = register();
        Instant before = Instant.now();
        upload(student);
        long edited = save(student, saveBody("First", List.of(29930), false));
        long newest = save(student, saveBody("Second", List.of(29930), false));
        mvc.perform(student.request(get("/api/plans/current"))).andExpect(jsonPath("$.id").value(newest));

        JsonNode updated = body(mvc.perform(student.request(put("/api/plans/" + edited))
                        .contentType(MediaType.APPLICATION_JSON).content(saveBody("First edited", List.of(29930), false)))
                .andExpect(status().isOk()).andReturn());
        JsonNode current = body(mvc.perform(student.request(get("/api/plans/current")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(edited)).andReturn());
        assertThat(current.get("updatedAt").asText()).isEqualTo(updated.get("updatedAt").asText());
        mvc.perform(student.request(get("/api/plans/" + edited)))
                .andExpect(jsonPath("$.sections[0].meetings[0].start").value("14:00"));

        JsonNode record = body(mvc.perform(student.request(get("/api/academic-record")))
                .andExpect(status().isOk()).andReturn());
        Instant after = Instant.now();
        Long planEpoch = jdbc.queryForObject("SELECT FLOOR(UNIX_TIMESTAMP(updated_at)) FROM plans WHERE id = ?", Long.class, edited);
        Long recordEpoch = jdbc.queryForObject("SELECT FLOOR(UNIX_TIMESTAMP(updated_at)) FROM academic_records WHERE id = ?",
                Long.class, record.get("id").asLong());
        assertThat(planEpoch).isBetween(before.getEpochSecond(), after.getEpochSecond());
        assertThat(recordEpoch).isBetween(before.getEpochSecond(), after.getEpochSecond());
        assertThat(Instant.parse(current.get("updatedAt").asText()).getEpochSecond()).isEqualTo(planEpoch);
        assertThat(Instant.parse(record.get("updatedAt").asText()).getEpochSecond()).isEqualTo(recordEpoch);
    }

    @Test
    void registerUploadPreferencesGenerateSaveReloadEditAndDeleteWorkTogether() throws Exception {
        Client student = register();
        mvc.perform(student.request(get("/api/academic-record"))).andExpect(status().isNoContent());
        mvc.perform(student.request(get("/api/plans/current"))).andExpect(status().isNoContent());
        upload(student);
        mvc.perform(student.request(get("/api/academic-record"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.courses[?(@.courseId == 'CSCI 201')].status").value("INPROGRESS"))
                .andExpect(jsonPath("$.requirements").isNotEmpty());
        mvc.perform(student.request(get("/api/academic-record/eligibility").param("courseId", "CSCI 310")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.eligible").value(true));
        mvc.perform(student.request(get("/api/academic-record/eligibility").param("courseId", "CSCI 310")
                        .param("assumeInProgressCompleted", "false")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.missingPrerequisiteCourseIds[0]").value("CSCI 201"));
        mvc.perform(student.request(put("/api/preferences")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minUnits\":8,\"maxUnits\":18,\"preferredCourses\":[\"CSCI310\"]}"))
                .andExpect(status().isOk());
        JsonNode generated = body(mvc.perform(student.request(post("/api/plans/generate"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"startTerm\":20271,\"numTerms\":1}"))
                .andExpect(status().isOk()).andReturn());
        List<Integer> sectionIds = new ArrayList<>();
        for (JsonNode course : generated.get("terms").get(0).get("courses")) {
            for (JsonNode section : course.get("sectionIds")) sectionIds.add(Integer.parseInt(section.asText()));
        }
        assertThat(sectionIds).isNotEmpty();
        long id = save(student, saveBody("Generated spring", sectionIds, false));
        mvc.perform(student.request(get("/api/plans/" + id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.sections").isNotEmpty()).andExpect(jsonPath("$.check.valid").value(true));
        mvc.perform(student.request(get("/api/plans/current"))).andExpect(jsonPath("$.id").value(id));
        mvc.perform(student.request(put("/api/plans/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody("Edited spring", List.of(29950), false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Edited spring"))
                .andExpect(jsonPath("$.totalUnits").value(4));
        mvc.perform(student.request(delete("/api/plans/" + id + "/sections/29950")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sections").isEmpty());
        assertThat(courses.findById("CSCI 310")).isPresent();
        mvc.perform(student.request(delete("/api/plans/" + id))).andExpect(status().isNoContent());
        mvc.perform(student.request(get("/api/plans/" + id))).andExpect(status().isNotFound());
        mvc.perform(student.request(get("/api/plans"))).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void savedPlansEnforceOwnerIsolationAndCsrf() throws Exception {
        Client alice = register(); Client bob = register();
        long id = save(alice, saveBody("Private", List.of(29930), false));
        mvc.perform(get("/api/plans")).andExpect(status().isUnauthorized());
        mvc.perform(bob.request(get("/api/plans"))).andExpect(jsonPath("$").isEmpty());
        mvc.perform(bob.request(get("/api/plans/" + id))).andExpect(status().isNotFound());
        mvc.perform(bob.request(put("/api/plans/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody("Stolen", List.of(29950), false))).andExpect(status().isNotFound());
        mvc.perform(bob.request(delete("/api/plans/" + id))).andExpect(status().isNotFound());
        mvc.perform(bob.request(delete("/api/plans/" + id + "/sections/29930"))).andExpect(status().isNotFound());
        mvc.perform(post("/api/plans").session(alice.session()).contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody("No CSRF", List.of(), false))).andExpect(status().isForbidden());
        mvc.perform(alice.request(get("/api/plans/" + id))).andExpect(jsonPath("$.name").value("Private"));
    }

    @Test
    void invalidReplacementCannotDamageAnExistingPlan() throws Exception {
        Client student = register();
        long id = save(student, saveBody("Original", List.of(29930), false));
        for (String invalid : List.of(saveBody("Unknown", List.of(999999), false),
                saveBody("Duplicate", List.of(29930, 29930), false),
                saveBody("Two lectures", List.of(29910, 29911), false),
                "{\"name\":\"Wrong term\",\"term\":\"FALL\",\"year\":2027,\"sectionIds\":[29930]}",
                "{\"name\":\"Missing fields\"}")) {
            mvc.perform(student.request(put("/api/plans/" + id)).contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        }
        mvc.perform(student.request(get("/api/plans/" + id))).andExpect(jsonPath("$.name").value("Original"))
                .andExpect(jsonPath("$.sections[0].sectionId").value(29930));
    }

    @Test
    void publicCourseDetailsExposeSectionsPrerequisitesAndFilters() throws Exception {
        mvc.perform(get("/api/courses/CSCI 104L")).andExpect(status().isOk())
                .andExpect(jsonPath("$.prerequisiteCourseIds[0]").value("CSCI 103L"))
                .andExpect(jsonPath("$.sections[0].meetings[0].start").exists());
        mvc.perform(get("/api/courses/CSCI 104L/sections").param("term", "SPRING").param("year", "2027"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/courses/CSCI 104L/sections").param("term", "FALL"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/courses/CSCI 104L/sections").param("term", "WINTER"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        mvc.perform(get("/api/courses/ZZZZ 999")).andExpect(status().isNotFound());
    }

    @Test
    void mixedCaseCatalogSuffixWorksAcrossPreferencesGenerationCheckAndSaving() throws Exception {
        Client student = register();
        Course course = new Course("PHYS 151Lg"); course.setTitle("Physics"); course.setDepartment("PHYS"); course.setUnits(4);
        Section section = new Section(900101); section.setType(SectionType.LECTURE);
        section.setTerm(Term.SPRING); section.setYear(2027);
        section.addMeetingTime(new MeetingTime(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(11, 0), "Test"));
        course.addSection(section); courses.saveAndFlush(course);
        records.saveAndFlush(new AcademicRecord(student.id()));
        mvc.perform(student.request(put("/api/preferences")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferredCourses\":[\"phys151lg\"]}")).andExpect(status().isOk());
        assertThat(planning.load(student.id()).preferences().wantedCourseIds()).containsExactly("PHYS 151Lg");
        mvc.perform(student.request(post("/api/plans/generate")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTerm\":20271}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.terms[0].courses[0].courseId").value("PHYS 151Lg"))
                .andExpect(jsonPath("$.terms[0].courses[0].sectionIds[0]").value("900101"));
        mvc.perform(student.request(post("/api/plans/check")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courses\":[{\"courseId\":\"PHYS 151LG\",\"sections\":[{\"sectionId\":\"900101\"}]}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalUnits").value(4));
        long id = save(student, saveBody("Physics", List.of(900101), false));
        mvc.perform(student.request(get("/api/plans/" + id))).andExpect(jsonPath("$.check.valid").value(true));
        mvc.perform(student.request(put("/api/preferences")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"excludedCourses\":[\"PHYS151LG\"]}")).andExpect(status().isOk());
        assertThat(planning.load(student.id()).preferences().excludedCourseIds()).containsExactly("PHYS 151Lg");
    }

    @Test
    void catalogCancellationIsVisibleOnReloadAndRequiresExplicitReviewAcknowledgement() throws Exception {
        Client student = register();
        String catalog = """
                {"term":"SPRING","year":2027,"courses":[{"code":"COHE 101","title":"Cohesion test",
                 "units":4,"department":"COHE","sections":[{"id":900201,"type":"LEC","meetings":[]}]}]}
                """;
        imports.importCatalog(new ByteArrayInputStream(catalog.getBytes(StandardCharsets.UTF_8)));
        long id = save(student, saveBody("Catalog review", List.of(900201), false));
        imports.importCatalog(new ByteArrayInputStream(catalog.replace(
                "[{\"id\":900201,\"type\":\"LEC\",\"meetings\":[]}]", "[]").getBytes(StandardCharsets.UTF_8)));
        mvc.perform(student.request(get("/api/plans/" + id))).andExpect(jsonPath("$.needsReview").value(true))
                .andExpect(jsonPath("$.sections").isEmpty());
        mvc.perform(student.request(put("/api/plans/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody("Catalog review", List.of(), false)))
                .andExpect(jsonPath("$.needsReview").value(true));
        mvc.perform(student.request(put("/api/plans/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody("Catalog review", List.of(), true)))
                .andExpect(jsonPath("$.needsReview").value(false));
    }

    @Test
    void academicChecksUseRecordPrerequisitesAndDoNotTrustNewlySelectedCoursesAsEarnedCredit() throws Exception {
        Client student = register();
        AcademicRecord record = new AcademicRecord(student.id());
        record.setCourses(List.of(new RecordCourse("CSCI 103L", CourseStatus.INPROGRESS)));
        records.saveAndFlush(record);
        mvc.perform(student.request(post("/api/plans/check")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courses\":[{\"courseId\":\"CSCI 104L\"}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(true));
        mvc.perform(student.request(post("/api/plans/check")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courses\":[{\"courseId\":\"CSCI 104L\"},{\"courseId\":\"CSCI 201\"}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.issues[?(@.kind == 'MISSING_PREREQUISITE')]").isNotEmpty());
        mvc.perform(student.request(post("/api/plans/check")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courses\":[{\"courseId\":\"CSCI 103L\"}]}"))
                .andExpect(jsonPath("$.issues[?(@.kind == 'ALREADY_RECORDED')]").isNotEmpty());
    }
}
