package com.outreachpilot.enrichment;

import java.util.Hashtable;
import java.util.List;
import java.util.Locale;
import javax.naming.NameNotFoundException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import org.springframework.stereotype.Component;

/**
 * Syntax + MX only. Mailbox existence is not provable without probing, so we do not:
 * the app sends in small volumes and reacts to bounces instead.
 */
@Component
public class EmailVerifier {

    private static final List<String> ROLE_PREFIXES = List.of(
            "info", "hello", "contact", "support", "sales", "admin", "office",
            "team", "hr", "careers", "learning", "placement");

    public String verify(String email) {
        if (email == null || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            return "invalid";
        }
        String[] parts = email.split("@");
        if (parts.length != 2) {
            return "invalid";
        }
        String domain = parts[1];

        try {
            Attributes attributes = context().getAttributes("dns:/" + domain, new String[]{"MX"});
            Attribute mx = attributes.get("MX");
            if (mx == null || mx.size() == 0) {
                return "invalid";
            }
        } catch (NameNotFoundException e) {
            // A domain that does not resolve has no mailboxes.
            return "invalid";
        } catch (Exception e) {
            // A transient resolver failure should not silently discard a real lead.
            return "risky";
        }

        return ROLE_PREFIXES.contains(parts[0].toLowerCase(Locale.ROOT)) ? "role_based" : "valid";
    }

    private DirContext context() throws Exception {
        Hashtable<String, String> env = new Hashtable<>();
        env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
        env.put("com.sun.jndi.dns.timeout.initial", "4000");
        env.put("com.sun.jndi.dns.timeout.retries", "1");
        return new InitialDirContext(env);
    }
}
