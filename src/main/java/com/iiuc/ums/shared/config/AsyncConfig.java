package com.iiuc.ums.shared.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables background email delivery (@Async) and scheduled jobs (payment reminders). */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {
}
