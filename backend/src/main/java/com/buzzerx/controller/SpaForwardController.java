package com.buzzerx.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Forwards React SPA client-side routes to index.html when frontend and backend
 * are packaged together in the joint Docker image.
 */
@Controller
public class SpaForwardController {

    @GetMapping({
            "/",
            "/login",
            "/register",
            "/admin",
            "/admin/**",
            "/participant",
            "/participant/**"
    })
    public String forwardToSpa() {
        return "forward:/index.html";
    }
}
