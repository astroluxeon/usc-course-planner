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
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Placeholder data until the real catalog and STARS records exist. */
@Component
public class SamplePlanningInputSource implements PlanningInputSource {

    static final int SAMPLE_TERM = 20271; // Spring 2027

    @Override
    public PlanningInput load(UUID userId) {
        Map<String, CatalogCourse> catalog = new LinkedHashMap<>();
        add(catalog, course("CSCI 104", "Data Structures and Object Oriented Design", List.of("CSCI 103"), Set.of(),
                lecture("CSCI 104", "30001", "MW", "10:00", "11:50"),
                lab("CSCI 104", "30002", "F", "10:00", "11:50"),
                lab("CSCI 104", "30003", "TH", "16:00", "17:50")));
        add(catalog, course("CSCI 170", "Discrete Methods in Computer Science", List.of(), Set.of(),
                lecture("CSCI 170", "30011", "TH", "12:30", "13:50"),
                lecture("CSCI 170", "30012", "MW", "10:00", "11:20")));
        add(catalog, course("CSCI 201", "Principles of Software Development", List.of("CSCI 103"), Set.of(),
                lecture("CSCI 201", "30021", "TH", "14:00", "15:50"),
                lab("CSCI 201", "30022", "W", "16:00", "17:50")));
        add(catalog, course("CSCI 270", "Introduction to Algorithms and Theory of Computing",
                List.of("CSCI 104", "CSCI 170"), Set.of(),
                lecture("CSCI 270", "30031", "MW", "12:00", "13:50")));
        add(catalog, course("CSCI 350", "Introduction to Operating Systems", List.of("CSCI 201"), Set.of(Term.FALL)));
        add(catalog, course("CSCI 356", "Introduction to Computer Systems", List.of("CSCI 104"), Set.of()));
        add(catalog, course("MATH 225", "Linear Algebra and Linear Differential Equations", List.of(), Set.of(),
                lecture("MATH 225", "30041", "MWF", "09:00", "09:50")));
        add(catalog, course("MATH 226", "Calculus III", List.of(), Set.of(),
                lecture("MATH 226", "30051", "MWF", "11:00", "11:50")));
        add(catalog, course("WRIT 150", "Writing and Critical Reasoning", List.of(), Set.of(),
                lecture("WRIT 150", "30061", "TH", "09:30", "10:50"),
                lecture("WRIT 150", "30062", "MW", "14:00", "15:20")));
        add(catalog, course("ARLT 100", "Seminar in Arts and Letters", List.of(), Set.of(),
                lecture("ARLT 100", "30071", "TH", "11:00", "12:20")));
        add(catalog, course("AHIS 120", "Foundations of Western Art", List.of(), Set.of(),
                lecture("AHIS 120", "30081", "MW", "18:00", "19:20")));
        add(catalog, course("CLAS 150", "The Greeks and the West", List.of(), Set.of(),
                lecture("CLAS 150", "30091", "TH", "14:00", "15:20")));

        List<OpenRequirement> requirements = List.of(
                new OpenRequirement("CSCI-CORE", "CSCI core", RequirementType.MAJOR,
                        List.of("CSCI 104", "CSCI 170", "CSCI 201", "CSCI 270", "CSCI 350", "CSCI 356"), 5),
                new OpenRequirement("MATH", "Math elective", RequirementType.MAJOR,
                        List.of("MATH 225", "MATH 226"), 1),
                new OpenRequirement("GE-A", "GE-A: The Arts", RequirementType.GE,
                        List.of("ARLT 100", "AHIS 120", "CLAS 150"), 1),
                new OpenRequirement("WRIT", "Writing", RequirementType.GE, List.of("WRIT 150"), 1));

        return new PlanningInput(Set.of(), Set.of("CSCI 103"), requirements, catalog,
                new PlanningPreferences(12.0, 18.0, Set.of(DayOfWeek.FRIDAY), null, null, Set.of(), Set.of(), Set.of()));
    }

    private static void add(Map<String, CatalogCourse> catalog, CatalogCourse c) {
        catalog.put(c.courseId(), c);
    }

    private static CatalogCourse course(String id, String name, List<String> prereqs, Set<Term> terms,
                                        CourseSection... sections) {
        return new CatalogCourse(id, name, 4, prereqs, terms, Set.of(), List.of(sections));
    }

    private static CourseSection lecture(String courseId, String id, String days, String start, String end) {
        return section(courseId, id, SectionType.LECTURE, days, start, end);
    }

    private static CourseSection lab(String courseId, String id, String days, String start, String end) {
        return section(courseId, id, SectionType.LAB, days, start, end);
    }

    private static CourseSection section(String courseId, String id, SectionType type, String days,
                                         String start, String end) {
        MeetingSlot slot = new MeetingSlot(parseDays(days), LocalTime.parse(start), LocalTime.parse(end));
        return new CourseSection(id, courseId, SAMPLE_TERM, type, List.of(slot), "Staff");
    }

    /** H = Thursday. */
    private static Set<DayOfWeek> parseDays(String days) {
        List<DayOfWeek> result = new ArrayList<>();
        for (char c : days.toCharArray()) {
            result.add(switch (c) {
                case 'M' -> DayOfWeek.MONDAY;
                case 'T' -> DayOfWeek.TUESDAY;
                case 'W' -> DayOfWeek.WEDNESDAY;
                case 'H' -> DayOfWeek.THURSDAY;
                case 'F' -> DayOfWeek.FRIDAY;
                default -> throw new IllegalArgumentException("Unknown day letter: " + c);
            });
        }
        return Set.copyOf(result);
    }
}
