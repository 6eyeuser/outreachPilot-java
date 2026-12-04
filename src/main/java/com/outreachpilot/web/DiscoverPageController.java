package com.outreachpilot.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Clean route for the discovery page, which is a static file. */
@Controller
public class DiscoverPageController {

    @GetMapping("/discover")
    public String discover() {
        return "redirect:/discover.html";
    }
}
