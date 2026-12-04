package com.outreachpilot.web;

import com.outreachpilot.support.Env;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StatusController {

    @GetMapping("/api/status")
    public Map<String, Object> status() {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> providers = new LinkedHashMap<>();
        providers.put("search", Env.hasSearchApi());
        providers.put("grok", Env.hasGrok());
        providers.put("ai", Env.aiProvider());
        providers.put("gmail", Env.hasGmail());
        out.put("demoMode", Env.isDemoMode());
        out.put("status", providers);
        return out;
    }
}
