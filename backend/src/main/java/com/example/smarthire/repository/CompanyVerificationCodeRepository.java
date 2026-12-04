package com.example.smarthire.repository;

import com.example.smarthire.entity.CompanyVerificationCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CompanyVerificationCodeRepository extends JpaRepository<CompanyVerificationCode, Long> {

    /**
     * The newest code issued for a company.
     *
     * <p>Only the newest matters: asking for a second code must invalidate the
     * first, otherwise a mailbox that receives three emails has three live
     * codes and the newest is not the one the user will use. Returning one
     * row rather than a list makes that the only possible reading.</p>
     */
    Optional<CompanyVerificationCode> findTopByCompanyIdOrderByCreatedAtDesc(Long companyId);

    /** How many codes this company has asked for recently — a spam signal. */
    long countByCompanyIdAndCreatedAtAfter(Long companyId,
                                           java.time.LocalDateTime since);
}
