package com.votesaathi.service;

import com.votesaathi.model.Setting;
import com.votesaathi.repo.SettingRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import java.util.HexFormat;

/**
 * Salted, shortened hash of a caller's network address, used only to spot many voters on one device.
 * The salt is random per installation, so the address cannot be recovered.
 * Behind a hosting proxy, Spring resolves the client address from X-Forwarded-For
 * (server.forward-headers-strategy=framework), so getRemoteAddr() is already the real client.
 */
@Component
public class SourceHasher {
    private final String salt;

    public SourceHasher(SettingRepository settings) {
        Setting s = settings.findById("sourceSalt").orElse(null);
        if (s == null) {
            byte[] b = new byte[16];
            Hashing.RANDOM.nextBytes(b);
            s = settings.save(new Setting("sourceSalt", HexFormat.of().formatHex(b)));
        }
        this.salt = s.getVal();
    }

    public String hash(HttpServletRequest req) { return Hashing.sha256(salt + "|" + req.getRemoteAddr()).substring(0, 16); }
}
