package com.astroluxeon.usccourseplanner.planner;

import java.util.UUID;

public interface PlanningInputSource {

    /** userId is null for guests. */
    PlanningInput load(UUID userId);
}
