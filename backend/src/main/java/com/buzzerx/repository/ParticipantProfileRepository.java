package com.buzzerx.repository;

import com.buzzerx.entity.AccountStatus;
import com.buzzerx.entity.ParticipantProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ParticipantProfileRepository extends JpaRepository<ParticipantProfile, Long> {
    Optional<ParticipantProfile> findByUserId(Long userId);
    Optional<ParticipantProfile> findByStudentIdIgnoreCase(String studentId);
    boolean existsByStudentIdIgnoreCase(String studentId);
    long countByApprovalStatus(AccountStatus status);

    @Query("SELECT DISTINCT p.department FROM ParticipantProfile p ORDER BY p.department ASC")
    List<String> findDistinctDepartments();

    @Query("""
        SELECT p FROM ParticipantProfile p
        JOIN FETCH p.user u
        WHERE (:dept IS NULL OR :dept = '' OR LOWER(p.department) = LOWER(:dept))
          AND (:status IS NULL OR p.approvalStatus = :status)
          AND (:search IS NULL OR :search = ''
               OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(p.studentId) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(COALESCE(p.college, '')) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(p.department) LIKE LOWER(CONCAT('%', :search, '%')))
        """)
    Page<ParticipantProfile> searchProfiles(
            @Param("search") String search,
            @Param("dept") String department,
            @Param("status") AccountStatus status,
            Pageable pageable);

    @Query("SELECT p FROM ParticipantProfile p JOIN FETCH p.user")
    List<ParticipantProfile> findAllWithUser();

    List<ParticipantProfile> findByApprovalStatus(AccountStatus status);
}
