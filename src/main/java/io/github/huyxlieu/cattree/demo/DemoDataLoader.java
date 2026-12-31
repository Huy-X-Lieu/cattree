package io.github.huyxlieu.cattree.demo;

import io.github.huyxlieu.cattree.catalog.Event;
import io.github.huyxlieu.cattree.catalog.Venue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;

@Component
public class DemoDataLoader implements CommandLineRunner {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    private final boolean isDemoModeOn;

    public DemoDataLoader(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                          JsonMapper jsonMapper, Clock clock,
                          @Value("${cattree.demo-data}") boolean isDemoModeOn){
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this. jsonMapper = jsonMapper;
        this.clock = clock;
        this.isDemoModeOn = isDemoModeOn;
    }

    @Override
    public void run(String... args) throws Exception{
        if(!isDemoModeOn) return;

        DemoData data = jsonMapper.readValue(Path.of("demo/demo-data.json").toFile(), DemoData.class);
        List<DemoUser> users = data.users();
        List<Venue> venues = data.venues();
        List<Event> events = data.events();


    }
}
