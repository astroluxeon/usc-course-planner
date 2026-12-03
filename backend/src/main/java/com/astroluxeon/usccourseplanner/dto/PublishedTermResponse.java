package com.astroluxeon.usccourseplanner.dto;

import com.astroluxeon.usccourseplanner.model.enums.Term;

public record PublishedTermResponse(int termCode, Term term, int year, long sectionCount) {}
