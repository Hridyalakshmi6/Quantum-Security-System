package com.security.hostids;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/host")
public class HostEventController {

    private final HostEventService service;

    public HostEventController(HostEventService service) {
        this.service = service;
    }

    /** Needs HOST_EVENT_INGEST (enforced in SecurityConfig). The caller is trusted, so the verdict is returned. */
    @PostMapping("/events")
    public Map<String, Object> ingest(@Valid @RequestBody HostEventRequest req) {
        return service.handle(req);
    }
}
