package com.astroluxeon.usccourseplanner.dto.plan;

import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

/** Current catalog data, shared by course selection and saved-plan responses. */
public record CatalogSectionResponse(int sectionId, String courseCode, SectionType type, Term term, int year,
                                     String instructor, Integer capacity, List<Meeting> meetings) {
    public record Meeting(DayOfWeek day, @JsonFormat(pattern = "HH:mm") LocalTime start,
                          @JsonFormat(pattern = "HH:mm") LocalTime end, String location) {}

    public static CatalogSectionResponse from(Section section) {
        List<Meeting> meetings = section.getMeetingTimes().stream()
                .map(m -> new Meeting(m.getDayOfWeek(), m.getStartTime(), m.getEndTime(), m.getLocation()))
                .sorted(Comparator.comparing(Meeting::day).thenComparing(Meeting::start)).toList();
        return new CatalogSectionResponse(section.getId(), section.getCourse().getCode(), section.getType(),
                section.getTerm(), section.getYear(), section.getInstructor(), section.getCapacity(), meetings);
    }
}
