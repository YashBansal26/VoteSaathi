package com.votesaathi.service;

import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Recent security events (wrong OTPs, failed face checks, double votes refused at booth sync) kept in memory
 * for the fraud screen. Holds a short hash of the EPIC, never the EPIC itself. Keeps the last 5,000 events.
 */
@Component
public class SignalLog {
    public record Event(String type, String who, Instant at) {}

    private final Deque<Event> events = new ArrayDeque<>();

    public synchronized void add(String type, String epic) {
        events.addLast(new Event(type, epic == null ? "" : Hashing.sha256("sig:" + epic).substring(0, 10), Instant.now()));
        while (events.size() > 5000) events.pollFirst();
    }

    public synchronized List<Event> since(Instant from) {
        List<Event> out = new ArrayList<>();
        for (Event e : events) if (!e.at().isBefore(from)) out.add(e);
        return out;
    }
}
