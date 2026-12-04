package com.example.smarthire;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Application entry point.
 *
 * <p>{@code @EnableScheduling} exists for the email outbox relay
 * ({@code OutboxRelay}), which needs a periodic tick to drain queued
 * notifications. Enabling scheduling is global — there is no per-bean switch
 * — so this also makes {@code @Scheduled} available to anything added later,
 * including the refresh-token sweeper, which remains a startup sweep by
 * deliberate choice (see {@code RefreshTokenSweeper} for why a background
 * timer is the wrong tool for that job).</p>
 */
@SpringBootApplication
@EnableScheduling
public class SmarthireApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmarthireApplication.class, args);
    }
}
