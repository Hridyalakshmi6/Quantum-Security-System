package com.security.behaviour;

import com.security.auth.AuthUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class KeystrokeController {

    private final BehaviourService service;

    public KeystrokeController(BehaviourService service) {
        this.service = service;
    }

    /** Any logged-in user. The verdict is deliberately not returned: it would help an attacker tune typing. */
    @PostMapping("/keystrokes")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> keystrokes(@Valid @RequestBody KeystrokeRequest req,
                                          @AuthenticationPrincipal AuthUser user) {
        service.handleWindow(user, req.features());
        return Map.of("recorded", true);
    }
}
