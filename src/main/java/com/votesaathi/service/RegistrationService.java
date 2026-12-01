package com.votesaathi.service;

import com.votesaathi.model.*;
import com.votesaathi.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;

@Service
public class RegistrationService {
    private final RegistrationRepository regs;
    private final VoterRepository voters;
    private final AuditService audit;
    private final PollService counters;
    private final DuplicateService duplicates;
    private final FaceService faces;

    public RegistrationService(RegistrationRepository regs, VoterRepository voters, AuditService audit, PollService counters,
                               DuplicateService duplicates, FaceService faces) {
        this.regs = regs; this.voters = voters; this.audit = audit; this.counters = counters; this.duplicates = duplicates; this.faces = faces;
    }

    public record NewRegistration(String name, LocalDate dob, String gender, String mobile, String constituencyId,
                                  String address, String email, boolean declaration, String photo, double[] faceDescriptor) {
        public NewRegistration(String name, LocalDate dob, String gender, String mobile, String constituencyId, String address,
                               String email, boolean declaration) {
            this(name, dob, gender, mobile, constituencyId, address, email, declaration, null, null);
        }
    }
    public record StatusView(String ref, String status, String epic) {}

    @Transactional
    public String submit(NewRegistration r) {
        String name = r.name() == null ? "" : r.name().trim();
        name = name.replaceAll("\\s+", " ");
        if (name.length() < 3 || name.length() > 60 || !name.matches("[\\p{L}\\p{M}][\\p{L}\\p{M} .'-]*"))
            throw bad("Enter your full name using letters only.");
        if (r.dob() == null) throw bad("Enter your date of birth.");
        if (Period.between(r.dob(), LocalDate.now()).getYears() < 18) throw bad("You must be 18 or older to register.");
        if (r.mobile() == null || !r.mobile().matches("[6-9]\\d{9}")) throw bad("Enter a valid 10-digit mobile number.");
        if (r.constituencyId() == null || !ElectionData.isAssembly(r.constituencyId())) throw bad("Choose a constituency.");
        String email = r.email() == null ? "" : r.email().trim();
        if (!email.isEmpty() && (email.length() > 100 || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")))
            throw bad("Enter a valid email address or leave it empty.");
        if (r.dob().isBefore(LocalDate.now().minusYears(120))) throw bad("Check your date of birth.");
        if (r.address() == null || r.address().trim().length() < 5 || r.address().length() > 160) throw bad("Enter your full address.");
        if (!r.declaration()) throw bad("Please tick the declaration.");
        if (voters.existsByNameIgnoreCaseAndDob(name, r.dob()))
            throw new ApiException(HttpStatus.CONFLICT, "A voter with this name and date of birth is already on the roll.");
        String gender = switch (r.gender() == null ? "" : r.gender()) {
            case "Female", "Male", "Third gender" -> r.gender();
            default -> throw bad("Choose a gender.");
        };
        String photo = FaceService.cleanPhoto(r.photo());
        String face = photo != null && r.faceDescriptor() != null ? faces.clean(r.faceDescriptor()) : null;
        String ref = "REG-" + counters.next("regSeq", 100);
        Registration reg = new Registration(ref, name, r.dob(), gender, r.mobile(), r.constituencyId(), r.address().trim(), Instant.now());
        if (!email.isEmpty()) reg.setEmail(email);
        if (photo != null) reg.setPhoto(photo, face);
        reg.setDuplicateWarning(duplicates.warning(name, r.dob(), r.mobile()));
        regs.save(reg);
        audit.append("REG_SUBMIT", "Application " + ref + " for " + ElectionData.ASSEMBLY.get(r.constituencyId()));
        return ref;
    }

    public StatusView status(String ref) {
        Registration r = regs.findById(ref.trim().toUpperCase())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No application with that reference."));
        return new StatusView(r.getRef(), r.getStatus().name(), r.getEpic());
    }

    @Transactional
    public String approve(String ref, String by) {
        Registration r = pending(ref);
        String epic;
        do { epic = r.getConstituencyId() + (1_000_000 + Hashing.RANDOM.nextInt(9_000_000)); } while (voters.existsById(epic));
        Voter v = new Voter(epic, r.getName(), r.getDob(), r.getMobile(), r.getConstituencyId(), Hashing.RANDOM.nextInt(2));
        v.setEmail(r.getEmail());
        v.setRegisteredAt(Instant.now());
        v.setSource("REGISTRATION");
        v.setPhoto(r.getPhoto());
        v.setFaceDescriptor(r.getFaceDescriptor());
        voters.save(v);
        r.approve(epic);
        audit.append("REG_APPROVE", r.getRef() + " approved, EPIC issued by " + by);
        return epic;
    }

    @Transactional
    public void reject(String ref, String by) {
        pending(ref).reject();
        audit.append("REG_REJECT", ref + " rejected by " + by);
    }

    private Registration pending(String ref) {
        Registration r = regs.findById(ref).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No such application."));
        if (r.getStatus() != Registration.Status.PENDING) throw new ApiException(HttpStatus.CONFLICT, "Already decided.");
        return r;
    }

    private static ApiException bad(String m) { return new ApiException(HttpStatus.BAD_REQUEST, m); }
}
