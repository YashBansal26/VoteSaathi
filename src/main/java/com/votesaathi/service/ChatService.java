package com.votesaathi.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Voter help chatbot in English and Hindi. It always works offline from a built-in list of questions and answers
 * (matched by keywords in English, Hindi and Hinglish) plus live election status. When an OpenAI key is set, the same
 * answers and facts are given to the AI so it can reply more naturally; if the AI is off or fails, the built-in answer is used.
 */
@Service
public class ChatService {
    private final ElectionService elections;
    private final AiService ai;
    private final Map<String, Deque<Instant>> rate = new ConcurrentHashMap<>();

    public ChatService(ElectionService elections, AiService ai) { this.elections = elections; this.ai = ai; }

    record Faq(String id, List<String> keys, String en, String hi, String link) {}
    public record Reply(String answer, String lang, String source, String link, List<String> suggestions) {}

    static final List<Faq> FAQ = List.of(
        new Faq("how", List.of("how", "vote", "cast", "steps", "kaise", "karu", "karen", "डालें", "कैसे", "वोट", "मतदान"),
            "To vote: open the Vote page, enter your EPIC number, date of birth and the captcha, then the OTP sent to your mobile or email. If you registered a photo, look at the camera for a quick face check. Choose an open election and press the blue button next to your candidate. Check the VVPAT slip and keep your receipt code.",
            "वोट देने के लिए: वोट पेज खोलें, अपना EPIC नंबर, जन्म तिथि और कैप्चा भरें, फिर मोबाइल या ईमेल पर आया OTP डालें। अगर आपने फ़ोटो दर्ज की है तो चेहरे की जाँच के लिए कैमरे की ओर देखें। खुला चुनाव चुनें और अपने उम्मीदवार के आगे नीला बटन दबाएँ। VVPAT पर्ची देखें और अपना रसीद कोड संभाल कर रखें।", "#vote"),
        new Faq("epic", List.of("epic", "voter id", "card", "number", "id number", "पहचान", "कार्ड", "ईपिक", "नंबर"),
            "Your EPIC number is the number on your Voter ID card: 3 letters followed by 7 digits, like NVP1024581. New voters get one when the election office approves their registration.",
            "EPIC नंबर आपके मतदाता पहचान पत्र पर लिखा नंबर है: 3 अक्षर और फिर 7 अंक, जैसे NVP1024581। नए मतदाताओं को पंजीकरण स्वीकृत होने पर यह नंबर मिलता है।", "#register"),
        new Faq("register", List.of("register", "registration", "new voter", "apply", "enrol", "form 6", "naam", "jodna", "पंजीकरण", "नया", "आवेदन", "नाम"),
            "Any Indian citizen aged 18 or over can register on the Register page. You get a reference number like REG-101. The returning officer reviews it, and once approved you can check the status there to get your EPIC number.",
            "18 वर्ष या उससे अधिक आयु का कोई भी भारतीय नागरिक पंजीकरण पेज पर आवेदन कर सकता है। आपको REG-101 जैसा संदर्भ नंबर मिलेगा। निर्वाचन अधिकारी इसकी जाँच करते हैं, और स्वीकृत होने पर वहीं स्थिति देखकर आपको EPIC नंबर मिल जाएगा।", "#register"),
        new Faq("booth", List.of("booth", "polling station", "where", "location", "slip", "map", "kahan", "kidhar", "बूथ", "केंद्र", "कहाँ", "पर्ची"),
            "Use Find booth: enter your EPIC number to see your polling station, its address and map, and your part and serial number. You can also download your voter slip as a PDF with your date of birth.",
            "'बूथ खोजें' पेज पर अपना EPIC नंबर डालें। आपको मतदान केंद्र, उसका पता, नक्शा, भाग संख्या और क्रम संख्या दिखेगी। जन्म तिथि डालकर मतदाता पर्ची PDF भी डाउनलोड कर सकते हैं।", "#booth"),
        new Faq("otp", List.of("otp", "code", "sms", "not received", "nahi aaya", "message", "ओटीपी", "नहीं", "आया"),
            "The OTP goes to the mobile number (or email) registered with your EPIC and is valid for 5 minutes. If it does not arrive, go back and request a new one. You can ask for 5 OTPs in 10 minutes; after 3 wrong tries you must start again.",
            "OTP आपके EPIC से जुड़े मोबाइल नंबर (या ईमेल) पर जाता है और 5 मिनट तक मान्य रहता है। न आए तो वापस जाकर नया OTP माँगें। 10 मिनट में 5 बार OTP माँग सकते हैं; 3 बार गलत डालने पर फिर से शुरू करना होगा।", "#vote"),
        new Faq("face", List.of("face", "camera", "photo", "selfie", "match", "chehra", "चेहरा", "कैमरा", "फ़ोटो", "फोटो"),
            "If you registered with a photo, the site checks your face against it before you vote. The check runs on your own device; your camera picture is never uploaded. Use good light and look straight at the camera. You get 3 tries; if it still fails, vote in person at your booth.",
            "अगर आपने फ़ोटो के साथ पंजीकरण किया है तो वोट से पहले आपके चेहरे का मिलान होता है। यह जाँच आपके अपने डिवाइस पर होती है; कैमरे की तस्वीर अपलोड नहीं होती। अच्छी रोशनी में सीधे कैमरे की ओर देखें। 3 मौके मिलते हैं; फिर भी न मिले तो अपने बूथ पर जाकर वोट दें।", "#vote"),
        new Faq("verify", List.of("verify", "receipt", "counted", "check", "ledger", "proof", "रसीद", "जाँच", "गिना", "लेजर"),
            "After voting you get a receipt code like 7F3A-91C2-0B5E. On Verify receipt, enter it to confirm your vote was counted and to see its block in the public vote ledger. Anyone can check the whole ledger for tampering, right in the browser.",
            "वोट के बाद आपको 7F3A-91C2-0B5E जैसा रसीद कोड मिलता है। 'रसीद जाँचें' पेज पर इसे डालकर पुष्टि करें कि आपका वोट गिना गया और सार्वजनिक वोट लेजर में उसका ब्लॉक देखें। कोई भी पूरे लेजर में छेड़छाड़ की जाँच ब्राउज़र में ही कर सकता है।", "#verify"),
        new Faq("secret", List.of("secret", "private", "privacy", "who i voted", "safe", "gupt", "गुप्त", "सुरक्षित", "कौन"),
            "Your vote is secret. Your choice is stored apart from your identity, the receipt does not show whom you voted for, and the public ledger holds no names or choices.",
            "आपका वोट गुप्त है। आपकी पसंद आपकी पहचान से अलग रखी जाती है, रसीद में यह नहीं दिखता कि आपने किसे वोट दिया, और सार्वजनिक लेजर में न नाम है न पसंद।", null),
        new Faq("nota", List.of("nota", "none of the above", "koi nahi", "नोटा", "इनमें से कोई नहीं"),
            "NOTA means None of the above. It is the last button on every ballot. NOTA votes are counted and shown in the results, but NOTA cannot win a seat.",
            "नोटा का मतलब है 'इनमें से कोई नहीं'। यह हर मतपत्र का आखिरी बटन है। नोटा के वोट गिने और परिणामों में दिखाए जाते हैं, पर नोटा सीट नहीं जीत सकता।", "#candidates"),
        new Faq("results", List.of("result", "results", "winner", "won", "count", "nateeja", "parinam", "परिणाम", "नतीजा", "जीत", "गिनती"),
            "Results stay sealed until each poll closes. Then the Results page shows vote shares, winners and margins, and the Live map shows which party leads in each constituency.",
            "हर चुनाव बंद होने तक परिणाम सील रहते हैं। उसके बाद परिणाम पेज पर वोट प्रतिशत, विजेता और अंतर दिखते हैं, और लाइव नक्शे पर हर क्षेत्र में आगे चल रही पार्टी दिखती है।", "#results"),
        new Faq("candidates", List.of("candidate", "candidates", "affidavit", "criminal", "assets", "education", "ummidvar", "उम्मीदवार", "संपत्ति", "आपराधिक", "शिक्षा"),
            "The Candidates page shows each candidate's age, education, profession, assets, liabilities and pending criminal cases from their affidavit, with a side-by-side comparison and a plain-language summary.",
            "उम्मीदवार पेज पर हर उम्मीदवार की आयु, शिक्षा, पेशा, संपत्ति, देनदारी और लंबित आपराधिक मामले उनके हलफ़नामे से दिखते हैं, साथ में तुलना और सरल भाषा में सारांश भी।", "#candidates"),
        new Faq("twice", List.of("twice", "again", "change", "second", "dobara", "badal", "दोबारा", "बदल", "फिर से", "दो बार"),
            "You can vote once in each open election, and a vote cannot be changed after you press the button, just like an EVM. The system refuses a second vote for the same election.",
            "आप हर खुले चुनाव में एक बार वोट दे सकते हैं, और बटन दबाने के बाद वोट बदला नहीं जा सकता, बिल्कुल EVM की तरह। एक ही चुनाव में दूसरा वोट स्वीकार नहीं होता।", null),
        new Faq("access", List.of("blind", "audio", "disabled", "accessibility", "large text", "screen reader", "hindi", "language", "dikhai", "सुनाई", "दृष्टि", "भाषा", "बड़ा"),
            "On the ballot, press Audio ballot to hear the candidates; press a number to choose and Enter to vote. The A+ button makes text larger, and the हिं / EN button switches between Hindi and English.",
            "मतपत्र पर 'ऑडियो मतपत्र' दबाकर उम्मीदवारों के नाम सुनें; नंबर दबाकर चुनें और Enter से वोट दें। A+ बटन से अक्षर बड़े होते हैं, और हिं / EN बटन से हिंदी और अंग्रेज़ी बदलती है।", "#vote"),
        new Faq("eligible", List.of("age", "eligible", "18", "who can", "umar", "उम्र", "आयु", "योग्य"),
            "You can vote if you are an Indian citizen, 18 or older, and your name is on the electoral roll of your constituency.",
            "अगर आप भारतीय नागरिक हैं, 18 वर्ष या उससे अधिक आयु के हैं और आपका नाम अपने क्षेत्र की मतदाता सूची में है, तो आप वोट दे सकते हैं।", "#register"),
        new Faq("inperson", List.of("in person", "offline", "no internet", "booth officer", "physically", "बिना इंटरनेट", "बूथ पर", "व्यक्तिगत"),
            "You can also vote in person at your polling booth. The presiding officer checks your ID on an offline booth device, and those votes are uploaded safely once the booth is online. You still vote only once.",
            "आप अपने मतदान केंद्र पर जाकर भी वोट दे सकते हैं। पीठासीन अधिकारी बिना इंटरनेट वाले बूथ डिवाइस पर आपकी पहचान जाँचते हैं, और इंटरनेट मिलने पर ये वोट सुरक्षित रूप से भेज दिए जाते हैं। तब भी आप केवल एक बार वोट देते हैं।", "#booth"),
        new Faq("help", List.of("help", "helpline", "contact", "complaint", "problem", "madad", "सहायता", "मदद", "शिकायत", "संपर्क"),
            "This is a prototype, so there is no real helpline here. In a real Indian election you can call the Voter Helpline 1950 or contact your Electoral Registration Officer.",
            "यह एक प्रोटोटाइप है, इसलिए यहाँ कोई असली हेल्पलाइन नहीं है। असली भारतीय चुनाव में आप वोटर हेल्पलाइन 1950 पर कॉल कर सकते हैं या अपने निर्वाचक पंजीकरण अधिकारी से संपर्क कर सकते हैं।", null));

    static final Set<String> HINGLISH = Set.of("kaise", "kya", "kahan", "kab", "mera", "meri", "mujhe", "hai", "kare", "karu", "karen", "nahi", "kyu", "kaun", "batao", "chahiye");

    static String language(String q, String uiLang) {
        if (q.codePoints().anyMatch(c -> c >= 0x0900 && c <= 0x097F)) return "hi";
        long hits = Arrays.stream(q.toLowerCase(Locale.ROOT).split("[^a-z]+")).filter(HINGLISH::contains).count();
        if (hits >= 1) return "hi";
        return "hi".equals(uiLang) ? "hi" : "en";
    }

    /** Best FAQ for a question, or null. */
    static Faq match(String q) {
        String s = " " + q.toLowerCase(Locale.ROOT).replaceAll("[?!.,]", " ").replaceAll("\\s+", " ") + " ";
        Faq best = null;
        double bestScore = 0;
        for (Faq f : FAQ) {
            double score = 0;
            for (String k : f.keys()) if (s.contains(k.length() <= 3 ? " " + k + " " : k)) score += k.contains(" ") ? 2 : 1;
            // "vote" alone is everywhere; favour more specific topics
            if (f.id().equals("how")) score *= 0.6;
            if (score > bestScore) { bestScore = score; best = f; }
        }
        return bestScore > 0 ? best : null;
    }

    private static boolean asksSchedule(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        return s.matches(".*\\b(open|when|date|schedule|time|start|end|close|kab|khula)\\b.*") || s.contains("कब") || s.contains("खुला") || s.contains("तारीख");
    }

    String live(String lang) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(ElectionService.IST);
        StringBuilder sb = new StringBuilder();
        for (ElectionService.ElectionView v : elections.views()) {
            String st = switch (v.status()) {
                case OPEN -> "hi".equals(lang) ? "मतदान जारी, " + f.format(v.end()) + " IST तक" : "open until " + f.format(v.end()) + " IST";
                case UPCOMING -> "hi".equals(lang) ? f.format(v.start()) + " IST से शुरू" : "starts " + f.format(v.start()) + " IST";
                default -> "hi".equals(lang) ? "मतदान बंद" : "closed";
            };
            sb.append(sb.length() == 0 ? "" : "; ").append(v.name()).append(": ").append(st);
        }
        return sb.toString();
    }

    private void limit(String who) {
        var q = rate.computeIfAbsent(who == null ? "?" : who, k -> new ArrayDeque<>());
        synchronized (q) {
            Instant cut = Instant.now().minusSeconds(60);
            while (!q.isEmpty() && q.peekFirst().isBefore(cut)) q.pollFirst();
            if (q.size() >= 20) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many questions. Wait a minute and try again.");
            q.addLast(Instant.now());
        }
        if (rate.size() > 10_000) rate.clear();
    }

    public Reply ask(String question, String uiLang, String who) {
        String q = question == null ? "" : question.trim();
        if (q.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Type a question.");
        if (q.length() > 500) q = q.substring(0, 500);
        limit(who);
        String lang = language(q, uiLang);
        boolean hi = "hi".equals(lang);
        Faq f = match(q);
        String liveFacts = live(lang);
        String offline;
        String link = f == null ? null : f.link();
        if (asksSchedule(q) && (f == null || Set.of("how", "results").contains(f.id()))) {
            offline = (hi ? "अभी की स्थिति: " : "Right now: ") + liveFacts + ".";
            link = "#home";
        } else if (f != null) offline = hi ? f.hi() : f.en();
        else offline = hi ? "माफ़ कीजिए, मैं यह नहीं समझ पाया। आप वोट देने, पंजीकरण, बूथ, OTP, रसीद या परिणाम के बारे में पूछ सकते हैं।"
            : "Sorry, I did not understand that. You can ask about voting, registering, your booth, OTPs, receipts or results.";
        List<String> sugg = hi ? List.of("वोट कैसे दें?", "मेरा बूथ कहाँ है?", "OTP नहीं आया", "परिणाम कब आएँगे?")
            : List.of("How do I vote?", "Where is my booth?", "I did not get the OTP", "When are the results?");

        if (ai.enabled()) {
            StringBuilder kb = new StringBuilder();
            for (Faq x : FAQ) kb.append("- ").append(x.en()).append('\n');
            String system = "You are VoteSaathi Sahayak, the help assistant of VoteSaathi, a PROTOTYPE online voting website modelled on Indian elections "
                + "(all voters, parties and candidates are fictional). Answer only questions about using VoteSaathi or general voter information. "
                + "Never tell anyone whom to vote for and never give opinions about parties or candidates. Never ask for EPIC numbers, OTPs or other personal details. "
                + "Reply in " + (hi ? "simple Hindi (Devanagari script)" : "simple English") + ", in at most 4 short sentences, without markdown. "
                + "If the facts below do not cover the question, say you are not sure and suggest the Voter Helpline 1950 for real elections.\n\nFacts:\n" + kb
                + "- Live status: " + liveFacts;
            String a = ai.complete(system, q, 400);
            if (a != null) return new Reply(a, lang, "ai", link, sugg);
        }
        return new Reply(offline, lang, f == null && link == null ? "none" : "faq", link, sugg);
    }
}
