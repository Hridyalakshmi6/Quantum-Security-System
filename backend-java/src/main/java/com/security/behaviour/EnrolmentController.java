package com.security.behaviour;

import com.security.auth.AuthUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Task 2.9: real browser enrolment. Any logged-in user enrols their own typing rhythm. */
@RestController
@RequestMapping("/api/enrolment")
public class EnrolmentController {

    private final EnrolmentService service;

    public EnrolmentController(EnrolmentService service) {
        this.service = service;
    }

    @PostMapping("/samples")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> sample(@Valid @RequestBody EnrolmentSampleRequest req,
                                      @AuthenticationPrincipal AuthUser user) {
        return service.recordSample(user, req.features());
    }

    @GetMapping("/status")
    public Map<String, Object> status(@AuthenticationPrincipal AuthUser user) {
        return service.status(user);
    }

    @PostMapping("/train")
    public Map<String, Object> train(@Valid @RequestBody EnrolmentTrainRequest req,
                                     @AuthenticationPrincipal AuthUser user) {
        return service.train(user, req.password());
    }
}
