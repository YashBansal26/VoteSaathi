package com.votesaathi.repo;

import com.votesaathi.model.Translation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TranslationRepository extends JpaRepository<Translation, Long> {
    List<Translation> findByLang(String lang);
    List<Translation> findByLangAndStatus(String lang, Translation.Status status);
    List<Translation> findByLangAndSourceTextIn(String lang, Collection<String> sourceTexts);
    Optional<Translation> findByLangAndSourceText(String lang, String sourceText);
    long countByLangAndStatus(String lang, Translation.Status status);
}
