package com.security.rbac;

import com.security.auth.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class RoleController {

    private final RoleService service;

    public RoleController(RoleService service) {
        this.service = service;
    }

    @PutMapping("/users/{id}/role")
    public Map<String, Object> setRole(@PathVariable long id, @Valid @RequestBody RoleChangeRequest req,
                                       @AuthenticationPrincipal AuthUser actor, HttpServletRequest http) {
        return service.setRole(actor, id, req.role(), http.getRemoteAddr());
    }
}
