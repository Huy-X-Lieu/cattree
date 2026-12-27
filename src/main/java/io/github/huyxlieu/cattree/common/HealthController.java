package io.github.huyxlieu.cattree.common;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;


@RestController
public class HealthController {

    @GetMapping("/api/health")
    public Map<String, Boolean> getHealth() {
        return Map.of("ok", true);
    }
}
