package edu.cdgi.careerconnect.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.Loader;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import static edu.cdgi.careerconnect.exception.ApiException.bad;

@Component
public class PrivateFiles {
    public record File(String type, byte[] bytes) {}

    public File read(MultipartFile file, boolean video) {
        if (file == null || file.isEmpty()) return null;
        if (file.getSize() > 3 * 1024 * 1024) throw bad("Choose a file up to 3 MB.");
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length > 5 && new String(bytes,0,5,StandardCharsets.US_ASCII).equals("%PDF-")) {
                try (var pdf = Loader.loadPDF(bytes)) {
                    if (pdf.getNumberOfPages() < 1 || pdf.getNumberOfPages() > 30) throw bad("Upload a PDF with 1 to 30 pages.");
                }
                return new File("application/pdf",bytes);
            }
            if (video && bytes.length > 64 && (bytes[0]&255)==26 && (bytes[1]&255)==69 && (bytes[2]&255)==223 && (bytes[3]&255)==163
                    && new String(bytes,0,Math.min(bytes.length,512),StandardCharsets.ISO_8859_1).contains("webm")) {
                return new File("video/webm",bytes);
            }
            return new File("image/png", StudentPortfolio.normalizePhoto(bytes));
        } catch (IOException invalid) {
            throw bad("Upload a readable PDF, PNG, JPEG, or supported WebM recording.");
        }
    }
}
