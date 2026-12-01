package com.votesaathi.service;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.ElectionData.Election;
import com.votesaathi.model.Setting;
import com.votesaathi.repo.SettingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.List;

/**
 * Status and schedule of each election. An election is OPEN only while its scheduled
 * window is running and the returning officer has not closed it.
 */
@Service
public class ElectionService {
    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    public enum Status { UPCOMING, OPEN, CLOSED }

    public record Schedule(Instant start, Instant end) {}
    public record ElectionView(String id, String name, String type, String typeLabel, String body, Instant start, Instant end,
                               Status status, boolean closedByOfficer, int constituencies) {}

    private final SettingRepository settings;

    public ElectionService(SettingRepository settings) { this.settings = settings; }

    public Election get(String id) {
        return ElectionData.findElection(id == null ? "" : id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No such election."));
    }

    @Transactional
    public Schedule schedule(Election e) {
        Setting s = settings.findById("sched:" + e.id()).orElse(null);
        if (s == null) { // default: relative to the day the app first starts, so the demo always works
            Instant start = LocalDate.now(IST).plusDays(e.startOffsetDays()).atStartOfDay(IST).toInstant();
            Instant end = start.plus(Duration.ofDays(e.durationDays())).minusSeconds(1);
            s = settings.save(new Setting("sched:" + e.id(), start.toEpochMilli() + "|" + end.toEpochMilli()));
        }
        String[] p = s.getVal().split("\\|");
        return new Schedule(Instant.ofEpochMilli(Long.parseLong(p[0])), Instant.ofEpochMilli(Long.parseLong(p[1])));
    }

    @Transactional
    public void setSchedule(Election e, Instant start, Instant end) {
        if (start == null || end == null || !end.isAfter(start))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The poll must end after it starts.");
        Setting s = settings.findById("sched:" + e.id()).orElse(new Setting("sched:" + e.id(), ""));
        s.setVal(start.toEpochMilli() + "|" + end.toEpochMilli());
        settings.save(s);
    }

    public boolean closedByOfficer(Election e) {
        return settings.findById("poll:" + e.id()).map(s -> "closed".equals(s.getVal())).orElse(false);
    }

    @Transactional
    public void setClosedByOfficer(Election e, boolean closed) {
        Setting s = settings.findById("poll:" + e.id()).orElse(new Setting("poll:" + e.id(), "open"));
        s.setVal(closed ? "closed" : "open");
        settings.save(s);
    }

    @Transactional
    public Status status(Election e) {
        Schedule sc = schedule(e);
        Instant now = Instant.now();
        if (now.isBefore(sc.start())) return Status.UPCOMING;
        if (now.isAfter(sc.end()) || closedByOfficer(e)) return Status.CLOSED;
        return Status.OPEN;
    }

    public boolean isOpen(Election e) { return status(e) == Status.OPEN; }

    @Transactional
    public ElectionView view(Election e) {
        Schedule sc = schedule(e);
        return new ElectionView(e.id(), e.name(), e.type(), e.typeLabel(), e.body(), sc.start(), sc.end(), status(e),
            closedByOfficer(e), e.constituencies().size());
    }

    @Transactional
    public List<ElectionView> views() { return ElectionData.ELECTIONS.stream().map(this::view).toList(); }
}
