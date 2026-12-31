package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.Api.ProfileItemView;
import edu.cdgi.careerconnect.dto.StudentApi.*;
import edu.cdgi.careerconnect.entity.*;
import edu.cdgi.careerconnect.repository.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import static edu.cdgi.careerconnect.exception.ApiException.*;

@Service
@Transactional
public class StudentPortfolio {
    public static final String PHOTO = "PHOTO";
    public static final String RESUME = "RESUME";
    private final StudentDocumentRepository documents;
    private final StudentDetailsRepository details;
    private final CertificationRepository certifications;
    private final ResumeAnalyzer analyzer;

    public StudentPortfolio(StudentDocumentRepository documents, StudentDetailsRepository details,
                            CertificationRepository certifications, ResumeAnalyzer analyzer) {
        this.documents = documents;
        this.details = details;
        this.certifications = certifications;
        this.analyzer = analyzer;
    }

    @Transactional(readOnly=true)
    public Portfolio summarize(Student student, List<ProfileItemView> skills, List<ProfileItemView> education,
                               List<ProfileItemView> projects, List<ProfileItemView> certificates) {
        StudentDetails additional = details.findById(student.id).orElseGet(StudentDetails::new);
        Map<Long, CertificateInfo> certificateInfo = new HashMap<>();
        boolean photo = false;
        String resume = null;
        for (var file : documents.metadata(student.id)) {
            if (PHOTO.equals(file.getSlot())) photo = file.getFilename() != null;
            else if (RESUME.equals(file.getSlot())) resume = file.getFilename();
            else if (file.getCertificationId() != null) {
                certificateInfo.put(file.getCertificationId(), new CertificateInfo(file.getIssueDate(), file.getFilename()));
            }
        }
        Map<String, Boolean> completion = new LinkedHashMap<>();
        completion.put("Full name", present(student.account.name));
        completion.put("Email", present(student.account.email));
        completion.put("Phone", present(student.phone));
        completion.put("Profile photo", photo);
        completion.put("Education", !education.isEmpty());
        completion.put("Skills", !skills.isEmpty());
        completion.put("Projects", !projects.isEmpty());
        completion.put("Certifications", !certificates.isEmpty());
        completion.put("Resume", resume != null);
        completion.put("Career interests", present(additional.interests));
        completion.put("Profile summary", present(student.bio));
        var missing = completion.entrySet().stream().filter(entry -> !entry.getValue()).map(Map.Entry::getKey).toList();
        int percent = (int) Math.round(100.0 * (completion.size() - missing.size()) / completion.size());
        Map<String, Integer> points = new LinkedHashMap<>();
        points.put("Education", education.isEmpty() ? 0 : education.stream().anyMatch(item -> item.year() != null) ? 20 : 12);
        points.put("Skills", Math.min(20, (int) skills.stream().map(item -> item.title().toLowerCase(Locale.ROOT)).distinct().count() * 4));
        points.put("Projects", Math.min(20, projects.size() * 10));
        points.put("Certifications", Math.min(15, certificates.size() * 5));
        points.put("Work or internship experience", present(additional.experience) ? 15 : 0);
        points.put("Resume", resume != null ? 10 : 0);
        int strength = points.values().stream().mapToInt(Integer::intValue).sum();
        return new Portfolio(additional.interests, additional.experience, photo, resume, certificateInfo, percent, missing,
            new Score(strength, points));
    }

    public void saveDetails(long studentId, DetailsEdit body) {
        StudentDetails record = details.findById(studentId).orElseGet(StudentDetails::new);
        record.studentId = studentId;
        record.interests = body.interests();
        record.experience = body.experience();
        details.save(record);
    }

    public void certificateDate(long studentId, long certificateId, LocalDate issueDate) {
        Certification certificate = certificate(studentId, certificateId);
        StudentDocument document = record(studentId, certificateSlot(certificateId));
        document.certificationId = certificateId;
        document.issueDate = issueDate;
        certificate.credentialYear = issueDate.getYear();
        documents.save(document);
    }

    public void upload(long studentId, String slot, Long certificateId, MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 3L * 1024 * 1024) throw bad("Choose a file no larger than 3 MB.");
        if (certificateId != null) certificate(studentId, certificateId);
        String original = Objects.toString(file.getOriginalFilename(), "");
        String cleaned = original.replace('\\', '/');
        cleaned = cleaned.substring(cleaned.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").strip();
        if (cleaned.isEmpty() || cleaned.length() > 160) throw bad("Choose a file with a shorter name.");
        try {
            byte[] bytes = file.getBytes();
            String type;
            if (PHOTO.equals(slot)) {
                bytes = normalizePhoto(bytes);
                type = "image/png";
                cleaned = "profile-photo.png";
            } else if (cleaned.toLowerCase(Locale.ROOT).endsWith(".pdf") &&
                       bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
                type = "application/pdf";
                if (RESUME.equals(slot)) analyzer.readText(bytes, type);
            } else if (RESUME.equals(slot) && cleaned.toLowerCase(Locale.ROOT).endsWith(".txt")) {
                type = "text/plain";
                analyzer.readText(bytes, type);
            } else {
                throw bad(RESUME.equals(slot) ? "Choose a PDF or UTF-8 TXT resume." : "Choose a PDF certificate.");
            }
            StudentDocument document = record(studentId, slot);
            document.certificationId = certificateId;
            document.filename = cleaned;
            document.mediaType = type;
            document.content = bytes;
            documents.save(document);
        } catch (IOException error) {
            throw bad("The file could not be read.");
        }
    }

    @Transactional(readOnly=true)
    public StudentDocument download(long studentId, String slot) {
        return documents.findByStudentIdAndSlot(studentId, slot).filter(file -> file.content != null)
            .orElseThrow(() -> missing("File not found."));
    }

    @Transactional(readOnly=true)
    public AtsCheck analyze(long studentId) {
        StudentDocument resume = download(studentId, RESUME);
        return analyzer.analyze(resume.content, resume.mediaType);
    }

    public static String certificateSlot(long certificateId) {
        return "CERT:" + certificateId;
    }

    private Certification certificate(long studentId, long certificateId) {
        return certifications.findByIdAndStudentId(certificateId, studentId)
            .orElseThrow(() -> missing("Certification not found."));
    }

    private StudentDocument record(long studentId, String slot) {
        return documents.findByStudentIdAndSlot(studentId, slot).orElseGet(() -> {
            StudentDocument document = new StudentDocument();
            document.studentId = studentId;
            document.slot = slot;
            return document;
        });
    }

    static byte[] normalizePhoto(byte[] bytes) throws IOException {
        try (var source = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(source);
            if (!readers.hasNext()) throw bad("Choose a PNG or JPEG photo.");
            var reader = readers.next();
            try {
                String type = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!List.of("png", "jpeg", "jpg").contains(type)) throw bad("Choose a PNG or JPEG photo.");
                reader.setInput(source);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 4096 || height > 4096 || (long) width * height > 12_000_000) {
                    throw bad("Choose a photo under 4096 pixels per side and 12 megapixels.");
                }
                BufferedImage image = reader.read(0);
                double scale = Math.min(1, 512.0 / Math.max(width, height));
                BufferedImage thumbnail = new BufferedImage(Math.max(1, (int) (width * scale)),
                    Math.max(1, (int) (height * scale)), BufferedImage.TYPE_INT_ARGB);
                var graphics = thumbnail.createGraphics();
                try {
                    graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                        java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    graphics.drawImage(image, 0, 0, thumbnail.getWidth(), thumbnail.getHeight(), null);
                } finally {
                    graphics.dispose();
                }
                var output = new ByteArrayOutputStream();
                ImageIO.write(thumbnail, "png", output);
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        }
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }
}
