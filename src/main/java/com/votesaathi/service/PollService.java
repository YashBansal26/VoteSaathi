package com.votesaathi.service;

import com.votesaathi.model.Setting;
import com.votesaathi.repo.SettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Named counters stored in the settings table (e.g. registration reference numbers). */
@Service
public class PollService {
    private final SettingRepository settings;

    public PollService(SettingRepository settings) { this.settings = settings; }

    @Transactional
    public synchronized long next(String counter, long start) {
        Setting s = settings.findById(counter).orElse(new Setting(counter, String.valueOf(start)));
        long n = Long.parseLong(s.getVal()) + 1;
        s.setVal(String.valueOf(n));
        settings.save(s);
        return n;
    }
}
