package com.outreachpilot;

import com.outreachpilot.support.DotEnv;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class OutreachPilotApplication {

    public static void main(String[] args) {
        DotEnv.load();
        SpringApplication.run(OutreachPilotApplication.class, args);
    }
}
