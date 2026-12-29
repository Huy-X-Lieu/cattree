package io.github.huyxlieu.cattree.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.time.Clock;
import java.time.Instant;

@Configuration
@EnableJpaAuditing
public class ClockConfig {

    @Bean
    public Clock clock(){
        return Clock.systemUTC();

    }
}
