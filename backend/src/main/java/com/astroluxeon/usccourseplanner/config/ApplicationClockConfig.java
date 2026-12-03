package com.astroluxeon.usccourseplanner.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ApplicationClockConfig {
    @Bean
    public Clock applicationClock() { return Clock.system(ZoneId.of("America/Los_Angeles")); }
}
