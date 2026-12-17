package com.wesleyey.toEvent.services;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class EventReminderScheduler {

    private final NotificationService notificationService;

    public EventReminderScheduler(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Scheduled(fixedDelayString = "${notifications.scheduler.interval-ms:900000}", initialDelay = 60000)
    public void run() {
        notificationService.dispatchUpcomingReminders();
    }
}
