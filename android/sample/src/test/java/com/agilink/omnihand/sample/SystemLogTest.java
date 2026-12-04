package com.agilink.omnihand.sample;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SystemLogTest {
  @Test
  public void recentExceptionsAreKeptInOrderAndOldEntriesAreEvicted() {
    SystemLog log = new SystemLog();
    for (int index = 0; index < 210; ++index) {
      log.append("SDK", "error-" + index + "\n");
    }
    String text = log.text();
    assertFalse(text.contains("error-9\n"));
    assertTrue(text.indexOf("error-10\n") < text.indexOf("error-209\n"));
    log.clear();
    assertTrue(log.isEmpty());
    assertTrue(log.text().isEmpty());
  }

  @Test
  public void oversizedStackTraceIsBoundedAndCanBeFollowedByNewMessages() {
    SystemLog log = new SystemLog();
    log.append("APP", "x".repeat(100000));
    assertTrue(log.text().length() <= 65536);
    log.append("SDK", "new error");
    assertTrue(log.text().length() <= 65536);
    assertTrue(log.text().contains("new error"));
  }
}
