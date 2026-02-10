package com.fintech.trading.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Controller for serving HTML views.
 *
 * <p>This controller handles the server-side rendering of Thymeleaf templates
 * for the stress test UI. It uses standard Spring MVC annotations while the
 * rest of the application uses WebFlux - Spring supports mixing both.</p>
 */
@Controller
public class ViewController {

    /**
     * Serve the main dashboard page for single instance testing.
     *
     * @return View name for the dashboard template
     */
    @GetMapping("/")
    public String dashboard() {
        return "dashboard";
    }

    /**
     * Serve the comparison page for side-by-side C4 vs G1 testing.
     *
     * @return View name for the comparison template
     */
    @GetMapping("/compare")
    public String compare() {
        return "compare";
    }
}
