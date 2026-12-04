package com.agilink.omnihand.sample;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;

/** Bounded log shared by application workers and the settings page. */
final class SystemLog {
  private static final int MAX_ENTRIES = 200;
  private static final int MAX_CHARACTERS = 65536;
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
  private final ArrayDeque<String> entries = new ArrayDeque<>();
  private int characters;

  synchronized void append(String source, String message) {
    String entry = TIME.format(LocalTime.now()) + " [" + source + "] " + message + "\n";
    if (entry.length() > MAX_CHARACTERS) {
      entry = entry.substring(0, MAX_CHARACTERS - 2) + "…\n";
    }
    entries.addLast(entry);
    characters += entry.length();
    while (entries.size() > MAX_ENTRIES || characters > MAX_CHARACTERS) {
      characters -= entries.removeFirst().length();
    }
  }

  synchronized void clear() {
    entries.clear();
    characters = 0;
  }

  synchronized boolean isEmpty() {
    return entries.isEmpty();
  }

  synchronized String text() {
    StringBuilder result = new StringBuilder(characters);
    for (String entry : entries) {
      result.append(entry);
    }
    return result.toString();
  }
}
