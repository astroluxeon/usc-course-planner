package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.Preferences;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.Requirement;
import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.model.UnavailableTime;
import com.astroluxeon.usccourseplanner.model.enums.CoursePreference;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.planner.CatalogCourse;
import com.astroluxeon.usccourseplanner.planner.CourseSection;
import com.astroluxeon.usccourseplanner.planner.MeetingSlot;
import com.astroluxeon.usccourseplanner.planner.OpenRequirement;
import com.astroluxeon.usccourseplanner.planner.PlanningInput;
import com.astroluxeon.usccourseplanner.planner.PlanningInputSource;
import com.astroluxeon.usccourseplanner.planner.PlanningPreferences;
import com.astroluxeon.usccourseplanner.repository.AcademicRecordRepository;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.PreferencesRepository;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds planner input from the user's STARS record, preferences, and the course catalog. */
@Service
public class DatabasePlanningInputSource implements PlanningInputSource {

    private final AcademicRecordRepository records;
    private final PreferencesRepository preferences;
    private final CourseRepository courses;

    public DatabasePlanningInputSource(AcademicRecordRepository records, PreferencesRepository preferences,
                                       CourseRepository courses) {
        this.records = records;
        this.preferences = preferences;
        this.courses = courses;
    }

    @Override
    @Transactional(readOnly = true)
    public PlanningInput load(UUID userId) {
        AcademicRecord record = records.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Upload your STARS report before generating a plan."));

        Set<String> completed = new HashSet<>();
        Set<String> inProgress = new HashSet<>();
        for (RecordCourse c : record.getCourses()) {
            switch (c.getCourseStatus()) {
                case COMPLETED, TRANSFERRED -> completed.add(c.getCourseId());
                case INPROGRESS -> inProgress.add(c.getCourseId());
            }
        }

        List<OpenRequirement> requirements = new ArrayList<>();
        Map<String, Set<RequirementType>> typesByCourse = new HashMap<>();
        List<Requirement> required = record.getRequired();
        for (int i = 0; i < required.size(); i++) {
            Requirement r = required.get(i);
            Set<String> options = new LinkedHashSet<>(canonicalIds(new LinkedHashSet<>(r.getCourseOptions())));
            if (r.getTag() != null) {
                courses.findByTags_Name(r.getTag().getName()).forEach(c -> options.add(c.getCode()));
            }
            String id = r.getId() == null ? "req-" + i : String.valueOf(r.getId());
            requirements.add(new OpenRequirement(id, r.getDescription(), r.getRequirementType(),
                    List.copyOf(options), r.getCoursesNeeded(), toDouble(r.getUnitsNeeded())));
            options.forEach(c -> typesByCourse.computeIfAbsent(c, k -> new HashSet<>()).add(r.getRequirementType()));
        }

        PlanningPreferences prefs = preferences.findById(userId)
                .map(DatabasePlanningInputSource::toPreferences)
                .orElse(PlanningPreferences.defaults());
        prefs = new PlanningPreferences(prefs.minUnits(), prefs.maxUnits(), prefs.noClassesOn(),
                prefs.preferredStart(), prefs.preferredEnd(), canonicalIds(prefs.wantedCourseIds()),
                canonicalIds(prefs.excludedCourseIds()), prefs.unavailableTimes());

        Set<String> wanted = new LinkedHashSet<>(typesByCourse.keySet());
        wanted.addAll(prefs.wantedCourseIds());
        Map<String, CatalogCourse> catalog = loadCatalog(wanted, typesByCourse);

        return new PlanningInput(canonicalIds(completed), canonicalIds(inProgress), requirements, catalog, prefs);
    }

    private Set<String> canonicalIds(Set<String> ids) {
        Set<String> canonical = new HashSet<>();
        for (String id : ids) {
            canonical.add(courses.findByCodeIgnoreCase(id).map(Course::getCode).orElse(id));
        }
        return canonical;
    }

    /** Loads the given courses plus every prerequisite they lead to. */
    private Map<String, CatalogCourse> loadCatalog(Set<String> courseIds, Map<String, Set<RequirementType>> typesByCourse) {
        Map<String, CatalogCourse> catalog = new LinkedHashMap<>();
        Deque<Course> queue = new ArrayDeque<>(courses.findAllById(courseIds));
        while (!queue.isEmpty()) {
            Course course = queue.poll();
            if (catalog.containsKey(course.getCode())) {
                continue;
            }
            catalog.put(course.getCode(), toCatalogCourse(course, typesByCourse.getOrDefault(course.getCode(), Set.of())));
            queue.addAll(course.getPrerequisites());
        }
        return catalog;
    }

    static CatalogCourse toCatalogCourse(Course course, Set<RequirementType> types) {
        List<String> prereqs = course.getPrerequisites().stream().map(Course::getCode).sorted().toList();
        List<CourseSection> sections = course.getSections().stream().map(s -> toSection(course.getCode(), s)).toList();
        // Empty offeredTerms means "any term": the catalog holds one term's sections, not a full offering history.
        return new CatalogCourse(course.getCode(), course.getTitle(), course.getUnits(), prereqs,
                Set.copyOf(course.getOfferedTerms()), types, sections);
    }

    static CourseSection toSection(String courseId, Section s) {
        List<MeetingSlot> meetings = s.getMeetingTimes().stream()
                .map(m -> new MeetingSlot(Set.of(m.getDayOfWeek()), m.getStartTime(), m.getEndTime()))
                .toList();
        return new CourseSection(String.valueOf(s.getId()), courseId, termCode(s.getTerm(), s.getYear()),
                s.getType(), meetings, s.getInstructor());
    }

    static PlanningPreferences toPreferences(Preferences p) {
        Set<String> wanted = new HashSet<>();
        Set<String> excluded = new HashSet<>();
        p.getCourses().forEach((courseId, pref) -> (pref == CoursePreference.PREFERRED ? wanted : excluded).add(courseId));
        Set<MeetingSlot> blocked = new HashSet<>();
        for (UnavailableTime u : p.getUnavailableTimes()) {
            blocked.add(new MeetingSlot(Set.of(u.getDayOfWeek()), u.getStartTime(), u.getEndTime()));
        }
        return new PlanningPreferences(toDouble(p.getMinUnits()), toDouble(p.getMaxUnits()), p.getDaysOff(),
                p.getPreferredTimeStart(), p.getPreferredTimeEnd(), wanted, excluded, blocked);
    }

    static int termCode(Term term, int year) {
        return year * 10 + switch (term) {
            case SPRING -> 1;
            case SUMMER -> 2;
            case FALL -> 3;
        };
    }

    private static Double toDouble(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }
}
