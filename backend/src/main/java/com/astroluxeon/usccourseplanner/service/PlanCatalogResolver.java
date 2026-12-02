package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest;
import com.astroluxeon.usccourseplanner.exception.InvalidPreferencesException;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.MeetingTime;
import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fills in what a plan check request left out, using the course catalog: section meeting times,
 * section types, and course names and units. Values the request did send are kept as is, so the
 * plan view can still check sections the catalog doesn't have (for example a sample plan).
 */
@Service
public class PlanCatalogResolver {

    private final CourseRepository courseRepository;
    private final SectionRepository sectionRepository;

    public PlanCatalogResolver(CourseRepository courseRepository, SectionRepository sectionRepository) {
        this.courseRepository = courseRepository;
        this.sectionRepository = sectionRepository;
    }

    /**
     * Returns the courses with units and every section's meetings set.
     *
     * @throws InvalidPreferencesException (400) naming the course or section the catalog doesn't have
     */
    @Transactional(readOnly = true)
    public List<PlanCheckRequest.Course> resolve(List<PlanCheckRequest.Course> courses) {
        Map<Integer, Section> catalogSections = loadSectionsToLookUp(courses);
        Map<String, Optional<Course>> catalogCourses = new HashMap<>();

        List<PlanCheckRequest.Course> resolved = new ArrayList<>();
        for (PlanCheckRequest.Course course : courses) {
            String courseId = PreferencesNormalizer.courseKey(course.courseId());
            Optional<Course> catalogCourse = (course.units() == null || course.name() == null)
                    ? catalogCourses.computeIfAbsent(courseId, courseRepository::findByCodeIgnoreCase)
                    : Optional.empty();

            Double units = course.units();
            if (units == null) {
                units = catalogCourse.map(c -> (double) c.getUnits()).orElseThrow(() -> new InvalidPreferencesException(
                        courseId + " isn't in the course catalog, so its units must be included."));
            }
            String name = course.name() != null ? course.name() : catalogCourse.map(Course::getTitle).orElse(null);

            List<PlanCheckRequest.Section> sections = new ArrayList<>();
            for (PlanCheckRequest.Section section : course.sections()) {
                sections.add(section.meetings() != null ? section : fromCatalog(courseId, section, catalogSections));
            }
            resolved.add(new PlanCheckRequest.Course(courseId, name, units, sections));
        }
        return resolved;
    }

    /** One query for every section that needs its meetings looked up. */
    private Map<Integer, Section> loadSectionsToLookUp(List<PlanCheckRequest.Course> courses) {
        List<Integer> ids = new ArrayList<>();
        for (PlanCheckRequest.Course course : courses) {
            for (PlanCheckRequest.Section section : course.sections()) {
                if (section.meetings() == null) {
                    ids.add(sectionNumber(section.sectionId()));
                }
            }
        }
        Map<Integer, Section> found = new HashMap<>();
        if (!ids.isEmpty()) {
            sectionRepository.findAllById(ids).forEach(s -> found.put(s.getId(), s));
        }
        return found;
    }

    private static PlanCheckRequest.Section fromCatalog(String courseId, PlanCheckRequest.Section requested,
                                                        Map<Integer, Section> catalogSections) {
        Section section = catalogSections.get(sectionNumber(requested.sectionId()));
        if (section == null) {
            throw new InvalidPreferencesException("Section " + requested.sectionId().trim()
                    + " isn't in the course catalog. Include its meetings or pick another section.");
        }
        String owner = section.getCourse().getCode();
        if (!PreferencesNormalizer.courseKey(owner).equals(courseId)) {
            throw new InvalidPreferencesException("Section " + section.getId() + " belongs to " + owner
                    + ", not " + courseId + ".");
        }
        return new PlanCheckRequest.Section(
                String.valueOf(section.getId()),
                requested.type() != null ? requested.type() : section.getType(),
                meetings(section.getMeetingTimes()));
    }

    /**
     * The catalog stores one row per day; the API groups days that share a time, so Mon 12:00 and
     * Wed 12:00 become one meeting on Mon/Wed.
     */
    static List<PlanCheckRequest.Meeting> meetings(List<MeetingTime> rows) {
        Map<String, TreeSet<DayOfWeek>> daysByTime = new LinkedHashMap<>();
        Map<String, LocalTime[]> times = new LinkedHashMap<>();
        rows.stream()
                .sorted(Comparator.comparing(MeetingTime::getStartTime).thenComparing(MeetingTime::getDayOfWeek))
                .forEach(row -> {
                    String key = row.getStartTime() + "-" + row.getEndTime();
                    times.putIfAbsent(key, new LocalTime[] {row.getStartTime(), row.getEndTime()});
                    daysByTime.computeIfAbsent(key, k -> new TreeSet<>()).add(row.getDayOfWeek());
                });
        List<PlanCheckRequest.Meeting> meetings = new ArrayList<>();
        daysByTime.forEach((key, days) ->
                meetings.add(new PlanCheckRequest.Meeting(List.copyOf(days), times.get(key)[0], times.get(key)[1])));
        return meetings;
    }

    /** Catalog section ids are USC section numbers such as 29930. */
    private static int sectionNumber(String sectionId) {
        try {
            return Integer.parseInt(sectionId.trim());
        } catch (NumberFormatException e) {
            throw new InvalidPreferencesException("Section " + sectionId.trim()
                    + " isn't in the course catalog. Include its meetings or pick another section.");
        }
    }
}
