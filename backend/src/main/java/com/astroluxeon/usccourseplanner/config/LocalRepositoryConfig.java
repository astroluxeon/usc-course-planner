package com.astroluxeon.usccourseplanner.config;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@Configuration
@Profile("local")
@EnableJpaRepositories(
    basePackages = "com.astroluxeon.usccourseplanner.repository",
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.REGEX,
        pattern = ".*\\.(AcademicRecord|Plan|Preferences|RecordCourse|Requirement|Section|User)Repository"
    )
)
public class LocalRepositoryConfig {
}