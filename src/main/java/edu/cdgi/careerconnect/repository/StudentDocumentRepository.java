package edu.cdgi.careerconnect.repository;

import edu.cdgi.careerconnect.entity.StudentDocument;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StudentDocumentRepository extends JpaRepository<StudentDocument, Long> {
    interface Metadata {
        String getSlot();
        String getFilename();
        Long getCertificationId();
        LocalDate getIssueDate();
    }

    Optional<StudentDocument> findByStudentIdAndSlot(long studentId, String slot);

    @Query("""
        select d.slot as slot, d.filename as filename, d.certificationId as certificationId, d.issueDate as issueDate
        from StudentDocument d where d.studentId = :studentId
        """)
    List<Metadata> metadata(long studentId);
}
