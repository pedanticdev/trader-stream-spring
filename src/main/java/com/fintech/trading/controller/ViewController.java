package com.fintech.trading.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Controller for serving HTML views.
 */
@Controller
public class ViewController {

    /**
     * Landing page with cluster status and navigation.
     */
    @GetMapping("/")
    public String index() {
        return "index";
    }

    /**
     * Trade page for executing trades and viewing portfolio.
     */
    @GetMapping("/trade")
    public String trade() {
        return "trade";
    }

    /**
     * GC stress testing page.
     */
    @GetMapping("/stress")
    public String stress() {
        return "stress";
    }

    /**
     * Cluster comparison page for side-by-side C4 vs G1 testing.
     */
    @GetMapping("/compare")
    public String compare() {
        return "compare";
    }
}
