package com.votesaathi.service;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.Setting;
import com.votesaathi.model.Voter;
import com.votesaathi.model.VoterElection;
import com.votesaathi.repo.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.time.LocalDate;

/**
 * First start: loads fictional sample electors and officer accounts.
 * Every start: upgrades data saved by older single-election versions so nothing is lost
 * (old votes, receipts and poll status become part of the Vidhan Sabha election).
 */
@Component
public class DataSeeder implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    static final String[][] SAMPLE = {
        {"NVP1024581", "Aarav Sharma", "1990-04-12", "9810010000"}, {"NVP1024592", "Priya Menon", "1985-11-03", "9810110137"},
        {"NVP1024603", "Imran Khan", "2001-01-26", "9810210274"}, {"STE2048117", "Sneha Kulkarni", "1995-08-15", "9810310411"},
        {"STE2048128", "Gurpreet Kaur", "1978-02-09", "9810410548"}, {"STE2048139", "Rahul Das", "2003-06-30", "9810510685"},
        {"RGN3072254", "Ananya Reddy", "1999-12-01", "9810610822"}, {"RGN3072265", "Vikram Joshi", "1968-07-21", "9810710959"},
        {"RGN3072276", "Fatima Shaikh", "1992-03-18", "9810811096"}};

    private final VoterRepository voters;
    private final VoterElectionRepository participation;
    private final BallotRepository ballots;
    private final ReceiptRepository receipts;
    private final SettingRepository settings;
    private final AuditService audit;
    private final OfficerService officers;
    private final ElectionService elections;
    private final TranslationService translations;
    private final TransactionTemplate tx;
    private final LedgerService ledger;
    private final CandidateRegistry candidates;

    public DataSeeder(VoterRepository voters, VoterElectionRepository participation, BallotRepository ballots,
                      ReceiptRepository receipts, SettingRepository settings, AuditService audit, OfficerService officers,
                      ElectionService elections, TranslationService translations, TransactionTemplate tx,
                      LedgerService ledger, CandidateRegistry candidates) {
        this.ledger = ledger; this.candidates = candidates;
        this.voters = voters; this.participation = participation; this.ballots = ballots; this.receipts = receipts;
        this.settings = settings; this.audit = audit; this.officers = officers; this.elections = elections; this.translations = translations; this.tx = tx;
    }

    @Override
    public void run(String... args) {
        tx.executeWithoutResult(s -> {
            if (voters.count() == 0) {
                for (int i = 0; i < SAMPLE.length; i++) {
                    String[] v = SAMPLE[i];
                    Voter sample = new Voter(v[0], v[1], LocalDate.parse(v[2]), v[3], v[0].substring(0, 3), i % 2);
                    sample.setSource("SEED");
                    voters.save(sample);
                }
                audit.append("SETUP", "Electoral roll loaded with " + SAMPLE.length + " sample electors");
            }
            migrateLegacy();
            officers.seed();
            ElectionData.ELECTIONS.forEach(elections::schedule); // creates default schedules once
            translations.seed(); // built-in Hindi dictionary into the translation cache
            ledger.backfill();   // first start with the vote ledger: earlier votes become blocks
            candidates.apply();  // imported candidates onto the ballots
        });
    }

    /** Upgrades data from the single-election version. Safe to run on every start. */
    void migrateLegacy() {
        int b = ballots.assignLegacy("VS"), r = receipts.assignLegacy("VS"), p = 0;
        for (Voter v : voters.findByVotedTrue()) {
            if (participation.existsByEpicAndElectionId(v.getEpic(), "VS")) continue;
            Instant at = v.getVotedAt() == null ? Instant.now() : v.getVotedAt();
            participation.save(new VoterElection(v.getEpic(), "VS", v.getConstituencyId(), at, v.isSimulated()));
            p++;
        }
        Setting legacyPoll = settings.findById("poll").orElse(null);
        if (legacyPoll != null) {
            if (settings.findById("poll:VS").isEmpty()) settings.save(new Setting("poll:VS", legacyPoll.getVal()));
            settings.delete(legacyPoll);
        }
        if (b + r + p > 0) {
            log.info("Migrated {} ballots, {} receipts and {} voter marks into the Vidhan Sabha election", b, r, p);
            audit.append("MIGRATION", "Earlier data moved into Vidhan Sabha Election 2026: " + b + " ballots, " + r + " receipts, " + p + " voter marks");
        }
    }
}
