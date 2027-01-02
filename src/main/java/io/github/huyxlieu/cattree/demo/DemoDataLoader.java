package io.github.huyxlieu.cattree.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Component
public class DemoDataLoader implements CommandLineRunner {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JsonMapper jsonMapper;
    private final Clock clock;
    private final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);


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

//        Boolean hasEvents = jdbc.queryForObject(
//                "SELECT EXISTS (SELECT 1 FROM events)", Boolean.class);
//        if(Boolean.TRUE.equals(hasEvents)) return;

        DemoData data = jsonMapper.readValue(Path.of("demo/demo-data.json").toFile(), DemoData.class);
        List<DemoUser> users = data.users();
        List<DemoVenue> venues = data.venues();
        List<DemoEvent> events = data.events();

        log.info("Demo data: " + users.size() + " users, " +
                venues.size() + " venues, " +
                events.size() + " events");
    }

    public void writeDemoUsers(List<DemoUser> users){
        String sql =
                "INSERT INTO users ('email','password_hash','first_name'," +
                        "'last_name','role','phone','status', 'created_at', 'updated_at') " +
                        "VALUES (?,?,?,?,?,?,?,?,?)";
        Instant now = Instant.now(clock);

        jdbc.batchUpdate(sql, users, users.size(), (ps, user) ->{
            ps.setString(1, user.email());
            ps.setString(2, user.password());
            ps.setString(3, user.firstName());
            ps.setString(4, user.lastName());
            ps.setString(5, user.role());
            ps.setString(6, user.phone());
            ps.setString(7, "ACTIVE");
            ps.setTimestamp(8, Timestamp.from(now));
            ps.setTimestamp(9, Timestamp.from(now));
        });
    }

}
