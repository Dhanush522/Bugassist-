package dev.bugassist;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// main entry point - this is what boots the whole backend up
@SpringBootApplication
public class BugAssistApplication {
    public static void main(String[] args) {
        SpringApplication.run(BugAssistApplication.class, args);
    }
}
