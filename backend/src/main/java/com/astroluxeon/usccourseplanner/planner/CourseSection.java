package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import java.util.List;

/** termCode uses USC format (20271 = Spring 2027). Empty meetings = TBA. */
public record CourseSection(
        String sectionId,
        String courseId,
        int termCode,
        SectionType type,
        List<MeetingSlot> meetings,
        String instructor) {

    public CourseSection {
        type = type == null ? SectionType.LECTURE : type;
        meetings = meetings == null ? List.of() : List.copyOf(meetings);
    }
}
