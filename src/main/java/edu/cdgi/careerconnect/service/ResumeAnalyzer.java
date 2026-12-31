package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.StudentApi.AtsCheck;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import static edu.cdgi.careerconnect.exception.ApiException.bad;

@Service
public class ResumeAnalyzer {
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w.-]+\\.[a-z]{2,}", Pattern.CASE_INSENSITIVE);

    public AtsCheck analyze(byte[] content, String type) {
        return score(readText(content, type));
    }

    public String readText(byte[] content, String type) {
        try {
            if ("text/plain".equals(type)) {
                String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
                if (text.indexOf(0) >= 0) throw bad("Upload a UTF-8 text document.");
                return text;
            }
            try (var document = Loader.loadPDF(content)) {
                if (document.getNumberOfPages() > 20) throw bad("Use a PDF with at most 20 pages.");
                return new PDFTextStripper().getText(document);
            }
        } catch (IOException error) {
            throw bad("Upload a readable PDF or UTF-8 text file without password protection.");
        }
    }

    static AtsCheck score(String text) {
        Map<String, Integer> points = new LinkedHashMap<>();
        List<String> feedback = new ArrayList<>();
        long words = Pattern.compile("[\\p{L}\\p{N}]+").matcher(text).results().count();
        check(points, feedback, "Readable text", words >= 40, 25, "Include at least 40 searchable words. Export a text-based PDF if this is a scan.");
        check(points, feedback, "Contact email", EMAIL.matcher(text).find(), 15, "Add a contact email in the main document text.");
        check(points, feedback, "Skills section", heading(text, "skills|technical skills|core skills"), 15, "Add a clearly titled Skills section.");
        check(points, feedback, "Education section", heading(text, "education|academic background|qualifications"), 15, "Add a clearly titled Education section.");
        check(points, feedback, "Experience or projects", heading(text, "experience|work experience|internships?|projects"), 20,
            "Add an Experience or Projects section with specific outcomes.");
        check(points, feedback, "Dates", Pattern.compile("\\b(?:19|20)\\d{2}\\b").matcher(text).find(), 10,
            "Include years for education, projects or experience.");
        if (feedback.isEmpty()) feedback.add("All local checks passed. Tailor the wording to the job requirements.");
        return new AtsCheck(points.values().stream().mapToInt(Integer::intValue).sum(), points, feedback);
    }

    private static boolean heading(String text, String alternatives) {
        return Pattern.compile("(?im)^\\h*(?:" + alternatives + ")\\h*:?\\h*$").matcher(text).find();
    }

    private static void check(Map<String, Integer> points, List<String> feedback, String name, boolean passed, int weight, String tip) {
        points.put(name, passed ? weight : 0);
        if (!passed) feedback.add(tip);
    }
}
