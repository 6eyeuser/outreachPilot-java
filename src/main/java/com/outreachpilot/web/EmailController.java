package com.outreachpilot.web;

import com.outreachpilot.mail.SendService;
import com.outreachpilot.service.EmailService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/emails")
public class EmailController {

    private final EmailService emails;
    private final SendService sender;

    public EmailController(EmailService emails, SendService sender) {
        this.emails = emails;
        this.sender = sender;
    }

    @GetMapping
    public Map<String, Object> queue() {
        return emails.queue();
    }

    @PatchMapping("/{id}")
    public Map<String, Object> act(@PathVariable String id,
            @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> in = body == null ? Map.of() : body;
        return emails.act(id, text(in, "action"), text(in, "subject"), text(in, "body"));
    }

    @PostMapping("/{id}/send")
    public Map<String, Object> send(@PathVariable String id) {
        return sender.send(id);
    }

    private static String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null ? null : String.valueOf(value);
    }
}
