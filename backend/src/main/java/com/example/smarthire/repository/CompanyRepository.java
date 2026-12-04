package com.example.smarthire.repository;

import com.example.smarthire.entity.Company;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CompanyRepository extends JpaRepository<Company, Long> {

    /**
     * Finds a company by the registration number.
     *
     * <p>Used only to refuse a duplicate: two recruiters setting up "Acme
     * Pvt Ltd" with the same CIN are almost certainly the same company, and
     * letting both exist splits its verification history in two. Matching on
     * the name alone would be wrong — identical names across countries are
     * routine — which is why the identifier, not the string, is the key.</p>
     */
    Optional<Company> findByRegistrationNumberIgnoreCase(String registrationNumber);

    /**
     * Companies with a document waiting to be read.
     *
     * <p>{@code REJECTED} is in the set on purpose: a company that was refused
     * and uploaded a better document is exactly what a reviewer should see
     * again, and excluding it would leave the applicant waiting forever for
     * a queue they are not in.</p>
     */
    java.util.List<Company> findByCertStoredNameIsNotNullAndVerificationStatusIn(
            java.util.Collection<com.example.smarthire.enums.CompanyVerificationStatus> statuses);
}
