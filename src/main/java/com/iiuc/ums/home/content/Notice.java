package com.iiuc.ums.home.content;

import java.time.LocalDate;

/**
 * A notice or announcement shown on the homepage.
 */
public record Notice(String title, String summary, String category, LocalDate publishedOn) {
}
