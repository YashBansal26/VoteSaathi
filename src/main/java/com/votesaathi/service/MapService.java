package com.votesaathi.service;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/**
 * Data for the live results map: every constituency with its location, turnout and, once the poll has closed and the
 * count is public, the party in the lead. While polling is open only turnout is shown, because counts stay sealed.
 */
@Service
public class MapService {
    private final OfficeService office;

    public MapService(OfficeService office) { this.office = office; }

    public record Leader(String candidate, String partyCode, String party, String symbol, long votes, long margin, double sharePct, boolean tie) {}
    public record Seat(String electionId, String id, int number, String name, String kind, double lat, double lon, String status,
                       long electors, long votesCast, double turnoutPct, Leader leader) {}
    public record Tally(String partyCode, String party, String symbol, int seats) {}
    public record MapData(String electionId, String electionName, String status, List<Seat> seats, List<Tally> tally, int declared, int total) {}

    @Transactional(readOnly = true)
    public MapData map(String electionId) {
        OfficeService.Results r = office.results(electionId);
        Election e = ElectionData.election(r.election().id());
        List<Seat> seats = new ArrayList<>();
        Map<String, Tally> tally = new LinkedHashMap<>();
        int declared = 0;
        for (OfficeService.ConstResult c : r.constituencies()) {
            Constituency con = ElectionData.findConstituency(e, c.id()).orElseThrow();
            double[] at = ElectionData.location(con);
            Leader lead = null;
            if (c.rows() != null && c.votesCast() > 0) {
                List<OfficeService.Row> real = c.rows().stream().filter(x -> !"NOTA".equals(x.partyCode()))
                    .sorted((a, b) -> Long.compare(b.votes(), a.votes())).toList();
                OfficeService.Row w = real.get(0);
                long second = real.size() > 1 ? real.get(1).votes() : 0;
                boolean tie = w.votes() == second;
                lead = new Leader(w.name(), w.partyCode(), w.party(), w.symbol(), w.votes(), w.votes() - second,
                    Math.round(w.votes() * 1000.0 / c.votesCast()) / 10.0, tie);
                if (!tie) {
                    declared++;
                    String key = w.partyCode() + "|" + w.symbol();
                    Tally t = tally.get(key);
                    tally.put(key, new Tally(w.partyCode(), w.party(), w.symbol(), t == null ? 1 : t.seats() + 1));
                }
            }
            seats.add(new Seat(e.id(), c.id(), c.number(), c.name(), c.kind(), at[0], at[1], r.election().status().name(), c.electors(),
                c.votesCast(), c.electors() == 0 ? 0 : Math.round(c.votesCast() * 1000.0 / c.electors()) / 10.0, lead));
        }
        List<Tally> t = new ArrayList<>(tally.values());
        t.sort((a, b) -> Integer.compare(b.seats(), a.seats()));
        return new MapData(e.id(), e.name(), r.election().status().name(), seats, t, declared, seats.size());
    }
}
