package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.MeetingTime;
import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.model.Tag;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import com.astroluxeon.usccourseplanner.repository.TagRepository;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile.CourseEntry;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile.MeetingEntry;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile.SectionEntry;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile.TagEntry;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogImportException;
import com.astroluxeon.usccourseplanner.service.catalog.ImportResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Loads course and section data into the database.
 *
 * For now the source is a catalog JSON file (src/main/resources/catalog/).
 * If we later pull from the USC Schedule of Classes API, convert the API
 * response into a CatalogFile and call importCatalog(CatalogFile): the
 * database logic stays the same.
 *
 * Rules (also in docs/catalog-updates.md):
 *  - Upsert: courses match on code, sections on section number, tags on name.
 *    Importing the same file twice changes nothing.
 *  - The file is the source of truth for its term: a section of a listed course
 *    that's in the DB for that term but missing from the file is deleted.
 *    Courses are never deleted.
 *  - Meeting times are replaced completely for every section in the file.
 *  - All-or-nothing: any validation error rolls back the whole import.
 *  - Unknown prerequisites are skipped with a warning, not an error.
 */
@Service
public class CourseDataService {

    private static final Logger log = LoggerFactory.getLogger(CourseDataService.class);

    private final CourseRepository courseRepository;
    private final SectionRepository sectionRepository;
    private final TagRepository tagRepository;
    private final ObjectMapper objectMapper;

    public CourseDataService(CourseRepository courseRepository,
                             SectionRepository sectionRepository,
                             TagRepository tagRepository,
                             ObjectMapper objectMapper) {
        this.courseRepository = courseRepository;
        this.sectionRepository = sectionRepository;
        this.tagRepository = tagRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ImportResult importCatalog(InputStream json) {
        CatalogFile file;
        try {
            file = objectMapper.readValue(json, CatalogFile.class);
        } catch (JacksonException e) {
            throw new CatalogImportException("Catalog file is not valid JSON: " + e.getMessage(), e);
        }
        return importCatalog(file);
    }

    @Transactional
    public ImportResult importCatalog(CatalogFile file) {
        Term term = parseTerm(file.term());
        int year = file.year();
        if (year < 2000 || year > 2100) {
            throw new CatalogImportException("\"year\" must be a 4-digit year like 2027, got: " + year);
        }
        String termLabel = term + " " + year;
        List<String> warnings = new ArrayList<>();

        // 1. Tags
        Map<String, Tag> tagsByName = new HashMap<>();
        for (TagEntry entry : nullSafe(file.tags())) {
            Tag tag = upsertTag(normalizeTag(entry.name()));
            if (entry.description() != null) tag.setDescription(entry.description());
            tagsByName.put(tag.getName(), tag);
        }

        // 2. Courses (fields + tags). Prerequisites wait until every course exists.
        List<CourseEntry> entries = nullSafe(file.courses());
        Map<String, Course> coursesByCode = new LinkedHashMap<>();
        int created = 0, updated = 0;

        for (CourseEntry entry : entries) {
            String code = normalizeCode(entry.code());
            validateCourse(entry, code);
            if (coursesByCode.containsKey(code)) {
                throw new CatalogImportException("Course " + code + " is listed twice");
            }

            Optional<Course> existing = courseRepository.findById(code);
            Course course = existing.orElseGet(() -> new Course(code));
            if (existing.isPresent()) updated++; else created++;

            course.setTitle(entry.title().trim());
            course.setUnits(entry.units());
            course.setDepartment(entry.department() != null
                    ? entry.department().trim().toUpperCase()
                    : code.split(" ")[0]);
            course.setDescription(entry.description());

            course.getTags().clear();
            for (String rawTag : nullSafe(entry.tags())) {
                String name = normalizeTag(rawTag);
                course.getTags().add(tagsByName.computeIfAbsent(name, this::upsertTag));
            }

            // save() returns the managed copy; keep using that one from here on
            coursesByCode.put(code, courseRepository.save(course));
        }

        // 3. Prerequisites
        for (CourseEntry entry : entries) {
            Course course = coursesByCode.get(normalizeCode(entry.code()));
            course.getPrerequisites().clear();
            for (String rawPrereq : nullSafe(entry.prerequisites())) {
                String prereqCode = normalizeCode(rawPrereq);
                Course prereq = coursesByCode.get(prereqCode);
                if (prereq == null) prereq = courseRepository.findById(prereqCode).orElse(null);
                if (prereq == null) {
                    warnings.add(course.getCode() + ": prerequisite " + prereqCode + " isn't in the catalog, skipped");
                } else if (prereq.getCode().equals(course.getCode())) {
                    warnings.add(course.getCode() + " lists itself as a prerequisite, skipped");
                } else {
                    course.getPrerequisites().add(prereq);
                }
            }
        }

        // 4. Sections + meeting times
        Set<Integer> seenSectionIds = new HashSet<>();
        int sectionsUpserted = 0, sectionsRemoved = 0;

        for (CourseEntry entry : entries) {
            Course course = coursesByCode.get(normalizeCode(entry.code()));
            Set<Integer> idsInFile = new HashSet<>();

            for (SectionEntry s : nullSafe(entry.sections())) {
                Integer id = s.id();
                String where = course.getCode() + " section " + id;
                if (id == null || id <= 0) {
                    throw new CatalogImportException(course.getCode() + ": a section is missing its id (USC section number)");
                }
                if (!seenSectionIds.add(id)) {
                    throw new CatalogImportException("Section " + id + " appears more than once in the file");
                }
                idsInFile.add(id);

                Section section = course.getSections().stream()
                        .filter(x -> x.getId().equals(id))
                        .findFirst()
                        .orElse(null);
                if (section == null) {
                    Optional<Section> elsewhere = sectionRepository.findById(id);
                    if (elsewhere.isPresent()) {
                        throw new CatalogImportException("Section " + id + " already belongs to "
                                + elsewhere.get().getCourse().getCode() + ", can't also add it to " + course.getCode());
                    }
                    section = new Section(id);
                    course.addSection(section);
                }

                section.setTerm(term);
                section.setYear(year);
                section.setType(parseSectionType(s.type(), where));
                section.setInstructor(s.instructor());
                section.setCapacity(s.capacity());

                section.clearMeetingTimes();
                for (MeetingEntry m : nullSafe(s.meetings())) {
                    addMeetings(section, m, where);
                }
                sectionsUpserted++;
            }

            // Sections of this course for this term that are no longer in the file get removed.
            List<Section> stale = course.getSections().stream()
                    .filter(x -> x.getTerm() == term && x.getYear() == year && !idsInFile.contains(x.getId()))
                    .toList();
            for (Section x : stale) {
                course.removeSection(x);
                sectionsRemoved++;
            }
        }

        ImportResult result = new ImportResult(termLabel, tagsByName.size(), created, updated,
                sectionsUpserted, sectionsRemoved, List.copyOf(warnings));
        log.info("Catalog import for {}: {} courses created, {} updated, {} sections upserted, {} removed",
                termLabel, created, updated, sectionsUpserted, sectionsRemoved);
        warnings.forEach(w -> log.warn("Catalog import: {}", w));
        return result;
    }

    // ---- helpers ----

    private Tag upsertTag(String name) {
        return tagRepository.findByName(name).orElseGet(() -> tagRepository.save(new Tag(name)));
    }

    private void addMeetings(Section section, MeetingEntry m, String where) {
        if (m.days() == null || m.days().isEmpty()) {
            throw new CatalogImportException(where + ": meeting has no days");
        }
        LocalTime start = parseTime(m.start(), where);
        LocalTime end = parseTime(m.end(), where);
        if (!end.isAfter(start)) {
            throw new CatalogImportException(where + ": meeting ends (" + end + ") before it starts (" + start + ")");
        }
        for (String day : m.days()) {
            section.addMeetingTime(new MeetingTime(parseDay(day, where), start, end, m.location()));
        }
    }

    private static void validateCourse(CourseEntry entry, String code) {
        // USC suffixes more than one letter: the GE markers (g, m, p, w), the credit
        // restriction x and the lab L combine, giving real codes like PHYS 151Lg,
        // MUSC 200mgw and ACCT 410x. normalizeCode has already upper-cased them.
        // A single-letter rule rejected about one course in ten of the real catalog.
        if (!code.matches("[A-Z]{2,5} \\d{3}[A-Z]{0,4}")) {
            throw new CatalogImportException("Bad course code \"" + entry.code() + "\" (expected like \"CSCI 201\")");
        }
        requireText(entry.title(), code + ": missing title");
        if (entry.units() <= 0 || entry.units() > 8) {
            throw new CatalogImportException(code + ": units must be between 1 and 8, got " + entry.units());
        }
    }

    /** "csci201", "CSCI-201", " csci  201 " all become "CSCI 201". */
    static String normalizeCode(String raw) {
        if (raw == null) throw new CatalogImportException("A course is missing its code");
        String s = raw.trim().toUpperCase().replaceAll("[\\s\\-_]+", "");
        return s.replaceFirst("^([A-Z]+)(\\d)", "$1 $2");
    }

    static String normalizeTag(String raw) {
        return requireText(raw, "Empty tag name").trim().toUpperCase().replaceAll("\\s+", "-");
    }

    private static Term parseTerm(String raw) {
        try {
            return Term.valueOf(requireText(raw, "\"term\" is missing (FALL, SPRING or SUMMER)").trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CatalogImportException("\"term\" must be FALL, SPRING or SUMMER, got: " + raw);
        }
    }

    private static SectionType parseSectionType(String raw, String where) {
        String t = requireText(raw, where + ": missing type").trim().toUpperCase();
        return switch (t) {
            case "LEC", "LECTURE" -> SectionType.LECTURE;
            case "DIS", "DISC", "DISCUSSION" -> SectionType.DISCUSSION;
            case "LAB" -> SectionType.LAB;
            case "QZ", "QUIZ" -> SectionType.QUIZ;
            default -> throw new CatalogImportException(where + ": unknown section type \"" + raw
                    + "\" (use LECTURE, DISCUSSION, LAB or QUIZ)");
        };
    }

    private static DayOfWeek parseDay(String raw, String where) {
        String d = raw == null ? "" : raw.trim().toUpperCase();
        for (DayOfWeek day : DayOfWeek.values()) {
            if (day.name().equals(d) || day.name().substring(0, 3).equals(d)) return day;
        }
        if (d.equals("TH") || d.equals("R")) return DayOfWeek.THURSDAY;
        throw new CatalogImportException(where + ": unknown day \"" + raw + "\"");
    }

    private static LocalTime parseTime(String raw, String where) {
        try {
            return LocalTime.parse(requireText(raw, where + ": meeting missing start/end").trim());
        } catch (DateTimeParseException e) {
            throw new CatalogImportException(where + ": time \"" + raw + "\" must be HH:mm (24-hour)");
        }
    }

    private static String requireText(String s, String message) {
        if (s == null || s.isBlank()) throw new CatalogImportException(message);
        return s;
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? List.of() : list;
    }
}
