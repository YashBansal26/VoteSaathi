package com.votesaathi.service;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.ElectionData.Booth;
import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import com.votesaathi.model.Voter;
import com.votesaathi.repo.VoterRepository;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** "Know your polling station" lookup and the printable voter information slip (PDF). */
@Service
public class VoterInfoService {
    private final VoterRepository voters;
    private final ElectionService elections;

    public VoterInfoService(VoterRepository voters, ElectionService elections) {
        this.voters = voters; this.elections = elections;
    }

    public record PollDay(String electionId, String election, String constituency, Instant start, Instant end, String status) {}
    public record BoothInfo(String epic, String name, String assembly, int partNo, int serialNo, String station, String address,
                            double lat, double lon, List<PollDay> elections) {}

    public BoothInfo lookup(String epicRaw) {
        String epic = epicRaw == null ? "" : epicRaw.trim().toUpperCase();
        if (!epic.matches("[A-Z]{3}\\d{7}")) throw new ApiException(HttpStatus.BAD_REQUEST, "An EPIC number is 3 letters and 7 digits.");
        Voter v = voters.findById(epic).filter(x -> !x.isSimulated())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No voter found with that EPIC number."));
        return info(v);
    }

    private BoothInfo info(Voter v) {
        Booth b = ElectionData.booth(v.getConstituencyId(), v.getBooth());
        List<Voter> part = voters.findByConstituencyIdAndBoothOrderByEpic(v.getConstituencyId(), v.getBooth());
        int serial = 1;
        for (Voter x : part) { if (x.getEpic().equals(v.getEpic())) break; if (!x.isSimulated()) serial++; }
        List<PollDay> days = new ArrayList<>();
        for (Election e : ElectionData.ELECTIONS) {
            Constituency c = ElectionData.forVoter(e, v.getConstituencyId());
            ElectionService.ElectionView ev = elections.view(e);
            days.add(new PollDay(e.id(), e.name(), c.number() + " · " + c.name(), ev.start(), ev.end(), ev.status().name()));
        }
        return new BoothInfo(v.getEpic(), v.getName(), ElectionData.ASSEMBLY.get(v.getConstituencyId()), b.partNo(), serial,
            b.name(), b.address(), b.lat(), b.lon(), days);
    }

    /** The slip needs EPIC and date of birth, so nobody can print someone else's slip from the EPIC alone. */
    public byte[] slipPdf(String epicRaw, LocalDate dob) {
        String epic = epicRaw == null ? "" : epicRaw.trim().toUpperCase();
        Voter v = voters.findById(epic).filter(x -> !x.isSimulated() && x.getDob().equals(dob))
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No voter matches that EPIC number and date of birth."));
        BoothInfo i = info(v);
        DateTimeFormatter df = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a").withZone(ElectionService.IST);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A5, 36, 36, 36, 36);
        PdfWriter.getInstance(doc, out);
        doc.addTitle("Voter information slip");
        doc.open();
        Color indigo = new Color(26, 35, 126), saffron = new Color(255, 153, 51), grey = new Color(90, 90, 110);
        Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, indigo);
        Font small = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, grey);
        Font label = FontFactory.getFont(FontFactory.HELVETICA, 9, grey);
        Font value = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Color.BLACK);
        Paragraph h = new Paragraph("VoteSaathi · Voter Information Slip", title);
        doc.add(h);
        doc.add(new Paragraph("SAMPLE DOCUMENT · fictional data · not valid for any real election", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, saffron)));
        doc.add(Chunk.NEWLINE);
        PdfPTable t = new PdfPTable(2);
        t.setWidthPercentage(100);
        t.setWidths(new float[]{1.1f, 2f});
        String[][] rows = {
            {"Name", i.name()}, {"EPIC number", i.epic()}, {"Assembly constituency", i.assembly()},
            {"Part number", String.valueOf(i.partNo())}, {"Serial number in part", String.valueOf(i.serialNo())},
            {"Polling station", i.station()}, {"Address", i.address()}};
        for (String[] r : rows) {
            PdfPCell a = new PdfPCell(new Phrase(r[0], label)), b = new PdfPCell(new Phrase(r[1], value));
            for (PdfPCell c : new PdfPCell[]{a, b}) { c.setBorderColor(new Color(220, 222, 235)); c.setPadding(6); }
            t.addCell(a); t.addCell(b);
        }
        doc.add(t);
        doc.add(Chunk.NEWLINE);
        doc.add(new Paragraph("Polling dates (IST)", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, indigo)));
        for (PollDay d : i.elections())
            doc.add(new Paragraph("• " + d.election() + " — " + d.constituency() + ": " + df.format(d.start()) + " to " + df.format(d.end()),
                FontFactory.getFont(FontFactory.HELVETICA, 9.5f, Color.BLACK)));
        doc.add(Chunk.NEWLINE);
        doc.add(new Paragraph("Bring this slip and your EPIC card (or another approved photo ID). The slip alone is not proof of identity. "
            + "Map: https://www.openstreetmap.org/?mlat=" + i.lat() + "&mlon=" + i.lon() + "#map=17/" + i.lat() + "/" + i.lon(), small));
        doc.close();
        return out.toByteArray();
    }
}
