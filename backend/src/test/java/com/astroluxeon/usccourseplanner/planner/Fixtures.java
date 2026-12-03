package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Fixtures {

    static final int SPRING_2027 = 20271;
    static final int FALL_2027 = 20273;

    private Fixtures() {
    }

    static CatalogCourse course(String id, String... prereqs) {
        return new CatalogCourse(id, id, 4, List.of(prereqs), Set.of(), Set.of(),
                List.of(new CourseSection(id + "-lecture", id, SPRING_2027, SectionType.LECTURE, List.of(), "Staff")));
    }

    static CatalogCourse course(String id, double units) {
        return new CatalogCourse(id, id, units, List.of(), Set.of(), Set.of(), course(id).sections());
    }

    static CatalogCourse course(String id, double units, Set<Term> terms, List<CourseSection> sections,
                                String... prereqs) {
        return new CatalogCourse(id, id, units, List.of(prereqs), terms, Set.of(), sections);
    }

    static Map<String, CatalogCourse> catalog(CatalogCourse... courses) {
        Map<String, CatalogCourse> map = new LinkedHashMap<>();
        for (CatalogCourse c : courses) {
            map.put(c.courseId(), c);
        }
        return map;
    }

    static OpenRequirement req(String id, int needed, String... options) {
        return new OpenRequirement(id, id, RequirementType.MAJOR, List.of(options), needed);
    }

    static PlanningInput input(Map<String, CatalogCourse> catalog, List<OpenRequirement> reqs) {
        return new PlanningInput(Set.of(), Set.of(), reqs, catalog, null);
    }

    /** H = Thursday. */
    static MeetingSlot slot(String days, String start, String end) {
        List<DayOfWeek> list = new ArrayList<>();
        for (char c : days.toCharArray()) {
            list.add(switch (c) {
                case 'M' -> DayOfWeek.MONDAY;
                case 'T' -> DayOfWeek.TUESDAY;
                case 'W' -> DayOfWeek.WEDNESDAY;
                case 'H' -> DayOfWeek.THURSDAY;
                case 'F' -> DayOfWeek.FRIDAY;
                default -> throw new IllegalArgumentException(String.valueOf(c));
            });
        }
        return new MeetingSlot(Set.copyOf(list), LocalTime.parse(start), LocalTime.parse(end));
    }

    static CourseSection section(String courseId, String id, SectionType type, String days, String start, String end) {
        return new CourseSection(id, courseId, SPRING_2027, type, List.of(slot(days, start, end)), "Staff");
    }

    static CourseSection lecture(String courseId, String id, String days, String start, String end) {
        return section(courseId, id, SectionType.LECTURE, days, start, end);
    }
}
