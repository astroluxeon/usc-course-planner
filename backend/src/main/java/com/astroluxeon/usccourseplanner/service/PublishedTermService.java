package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.PublishedTermResponse;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.planner.TermCode;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Only current/next USC seasons with imported section data are selectable. Old catalog rows aren't publication evidence. */
@Service
public class PublishedTermService {
    private final SectionRepository sections;
    private final Clock clock;
    private final int configuredCurrent;

    @Autowired
    public PublishedTermService(SectionRepository sections, Clock clock,
                                @Value("${app.scheduling.current-term:0}") int configuredCurrent) {
        this.sections = sections; this.clock = clock; this.configuredCurrent = configuredCurrent;
        if (configuredCurrent != 0) TermCode.term(configuredCurrent);
    }

    public PublishedTermService(SectionRepository sections, Clock clock) { this(sections, clock, 0); }

    @Transactional(readOnly = true)
    public List<PublishedTermResponse> available() {
        LocalDate today = LocalDate.now(clock);
        // Season windows, not registration deadlines: Jan-May spring, Jun-Jul summer, Aug-Dec fall.
        int season = today.getMonthValue() <= 5 ? 1 : today.getMonthValue() <= 7 ? 2 : 3;
        int current = today.getYear() * 10 + season;
        if (configuredCurrent != 0) current = configuredCurrent;
        int next = current % 10 == 3 ? (current / 10 + 1) * 10 + 1 : current + 1;
        List<PublishedTermResponse> available = new ArrayList<>();
        for (int code : List.of(current, next)) {
            Term term = TermCode.term(code);
            long count = sections.countByTermAndYear(term, TermCode.year(code));
            if (count > 0) available.add(new PublishedTermResponse(code, term, TermCode.year(code), count));
        }
        return List.copyOf(available);
    }

    @Transactional(readOnly = true)
    public void requireAvailable(int code) {
        TermCode.term(code);
        if (available().stream().noneMatch(term -> term.termCode() == code)) {
            throw new IllegalArgumentException("Choose the current semester or a published next semester with section data loaded.");
        }
    }

    public void requireAvailable(Term term, int year) {
        requireAvailable(DatabasePlanningInputSource.termCode(term, year));
    }
}
