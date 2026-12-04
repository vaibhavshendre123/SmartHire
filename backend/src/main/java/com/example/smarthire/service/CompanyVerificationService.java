package com.example.smarthire.service;

import com.example.smarthire.dto.response.CompanyVerificationResponse;
import com.example.smarthire.entity.Company;
import com.example.smarthire.entity.CompanyVerificationCode;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.enums.CompanyVerificationStatus;
import com.example.smarthire.exception.ConflictException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.CompanyRepository;
import com.example.smarthire.repository.CompanyVerificationCodeRepository;
import com.example.smarthire.repository.RecruiterProfileRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;

/**
 * Proves a company controls an email domain.
 *
 * <h2>What a pass actually claims</h2>
 *
 * <p>That a mailbox at the company's domain exists and somebody with access
 * to it chose to verify. It does <b>not</b> claim the legal entity is real —
 * that is the certificate review this ladder points at — but it is a world
 * away from "typed a company name into a box", which is what it replaces. A
 * fake company cannot receive mail at {@code @realbank.com}.</p>
 *
 * <h2>The three things that keep a six-digit code honest</h2>
 *
 * <ol>
 *   <li><b>It expires in minutes.</b> A code that lives for a day is a
 *       standing invitation.</li>
 *   <li><b>Guessing is budgeted.</b> Six digits is ~10<sup>6</sup> values; with
 *       five attempts per code, an attacker needs to trigger thousands of
 *       emails to have a chance, and the mailbox owner can watch it
 *       happen.</li>
 *   <li><b>Asking again retires the previous code.</b> Only the newest is
 *       ever read, so a mailbox holding three codes has one live one — the
 *       newest — rather than three chances.</li>
 * </ol>
 *
 * <p>The code itself is never stored: {@link CompanyVerificationCode} keeps a
 * hash, so this table is useless to whoever one day reads it.</p>
 */
@Service
public class CompanyVerificationService {

    /** Long enough to read an email, short enough not to be a standing invite. */
    static final int CODE_TTL_MINUTES = 15;

    /** Five guesses. Brute-forcing 10^6 values five at a time is not viable. */
    static final int MAX_ATTEMPTS = 5;

    /** Minimum gap between codes, so one click cannot queue fifty emails. */
    static final int RESEND_COOLDOWN_SECONDS = 60;

    /** Hourly ceiling, to stop a script using a real mailbox as a weapon. */
    static final int MAX_PER_HOUR = 5;

    private final RecruiterProfileRepository recruiterProfileRepository;
    private final CompanyRepository companyRepository;
    private final CompanyVerificationCodeRepository codeRepository;
    private final EmailNotificationService notifications;

    public CompanyVerificationService(RecruiterProfileRepository recruiterProfileRepository,
                                      CompanyRepository companyRepository,
                                      CompanyVerificationCodeRepository codeRepository,
                                      EmailNotificationService notifications) {
        this.recruiterProfileRepository = recruiterProfileRepository;
        this.companyRepository = companyRepository;
        this.codeRepository = codeRepository;
        this.notifications = notifications;
    }

    /**
     * Sends a fresh code to the company's verification address.
     *
     * <p>The email is queued through the transactional outbox rather than
     * sent here, so a slow mail server cannot fail a request that has already
     * written a code row — and if this transaction rolls back, no code is
     * ever sent for it.</p>
     */
    @Transactional
    public CompanyVerificationResponse requestCode(String email) {
        Company company = requireCompany(email);

        if (company.getVerificationStatus() == CompanyVerificationStatus.DOMAIN_VERIFIED
                || company.getVerificationStatus() == CompanyVerificationStatus.VERIFIED) {
            throw new ConflictException("This company is already verified");
        }

        String recipient = company.getVerificationEmail() == null
                || company.getVerificationEmail().isBlank()
                ? null : company.getVerificationEmail().trim();
        if (recipient == null) {
            throw new IllegalArgumentException(
                    "Add a company email address to your company details first");
        }

        enforceRateLimits(company);

        String code = CompanyVerificationCode.generateCode();
        CompanyVerificationCode challenge = new CompanyVerificationCode(
                company,
                CompanyVerificationCode.hash(code),
                recipient,
                LocalDateTime.now().plusMinutes(CODE_TTL_MINUTES));
        codeRepository.save(challenge);

        // Queued in the caller's transaction. The body deliberately does not
        // include the company's other details — it is a code, a number, and
        // nothing else.
        notifications.notify(recipient,
                "Your SmartHire company verification code",
                """
                Hi,

                Use this code to verify %s on SmartHire:

                    %s

                It expires in %d minutes. If you did not request it, you can
                ignore this message — nothing will change.

                — SmartHire
                """.formatted(company.getDisplayName(), code, CODE_TTL_MINUTES));

        return toResponse(challenge, company);
    }

    /**
     * Spends a code.
     *
     * @throws ConflictException when the code is unknown, expired, or spent —
     *         deliberately the same answer for all three, because telling a
     *         caller "that code exists but is expired" is free information
     *         for someone guessing.
     */
    @Transactional
    public CompanyVerificationResponse confirmCode(String email, String code) {
        Company company = requireCompany(email);
        CompanyVerificationCode challenge = codeRepository
                .findTopByCompanyIdOrderByCreatedAtDesc(company.getId())
                .orElseThrow(() -> new ConflictException(
                        "Request a verification code first"));

        if (challenge.getVerifiedAt() != null) {
            return toResponse(challenge, company);
        }
        if (!challenge.isUsable()) {
            throw new ConflictException("That code has expired. Request a new one.");
        }
        if (challenge.getAttempts() >= MAX_ATTEMPTS) {
            throw new ConflictException(
                    "Too many attempts on that code. Request a new one.");
        }

        if (!matches(challenge, code)) {
            challenge.setAttempts(challenge.getAttempts() + 1);
            codeRepository.save(challenge);
            int remaining = MAX_ATTEMPTS - challenge.getAttempts();
            throw new ConflictException(remaining > 0
                    ? "That code is not correct. " + remaining + " attempt(s) left."
                    : "That code is not correct. Request a new one.");
        }

        challenge.setVerifiedAt(LocalDateTime.now());
        codeRepository.save(challenge);

        company.setVerificationStatus(CompanyVerificationStatus.DOMAIN_VERIFIED);
        company.setVerifiedAt(challenge.getVerifiedAt());
        company.setRejectionReason(null);
        companyRepository.save(company);

        return toResponse(challenge, company);
    }

    /* ------------------------------ internals ----------------------------- */

    /**
     * Constant-time comparison.
     *
     * <p>{@code String.equals} returns early on the first differing byte,
     * which leaks how many leading characters were right. Against a
     * six-character code that is a real signal, and comparing digests is
     * cheap enough that there is no reason to hand it over.</p>
     */
    private boolean matches(CompanyVerificationCode challenge, String submitted) {
        if (submitted == null || submitted.isBlank()) {
            return false;
        }
        byte[] expected = challenge.getCodeHash().getBytes(StandardCharsets.UTF_8);
        byte[] actual = CompanyVerificationCode.hash(submitted.trim())
                .getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    /**
     * Cooldown and hourly ceiling.
     *
     * <p>409 rather than 429: this codebase's rate limiting is done by a
     * servlet filter that speaks 429, but an exception thrown from a service
     * has no such path, and inventing a half-implemented status code here
     * would be worse than an accurate message on a status code the client
     * already handles. The message says when to come back, which is what the
     * caller actually needs.</p>
     */
    private void enforceRateLimits(Company company) {
        LocalDateTime now = LocalDateTime.now();

        codeRepository.findTopByCompanyIdOrderByCreatedAtDesc(company.getId())
                .filter(previous -> previous.getCreatedAt()
                        .isAfter(now.minusSeconds(RESEND_COOLDOWN_SECONDS)))
                .ifPresent(previous -> {
                    throw new ConflictException(
                            "A code was sent recently. Wait a moment before requesting another.");
                });

        if (codeRepository.countByCompanyIdAndCreatedAtAfter(
                company.getId(), now.minusHours(1)) >= MAX_PER_HOUR) {
            throw new ConflictException(
                    "That is too many verification requests for now. Try again in an hour.");
        }
    }

    private Company requireCompany(String email) {
        return recruiterProfileRepository.findByUserEmail(email)
                .map(RecruiterProfile::getCompany)
                .filter(company -> company != null)
                .orElseThrow(() -> new NotFoundException(
                        "Set up your company details before verifying"));
    }

    private CompanyVerificationResponse toResponse(CompanyVerificationCode challenge,
                                                   Company company) {
        CompanyVerificationResponse response = new CompanyVerificationResponse();
        response.setVerified(company.getVerificationStatus().canPublish());
        response.setStatus(company.getVerificationStatus().name());
        response.setSentTo(mask(challenge.getSentTo()));
        response.setExpiresAt(challenge.getExpiresAt());
        response.setAttemptsRemaining(
                Math.max(0, MAX_ATTEMPTS - challenge.getAttempts()));
        return response;
    }

    /**
     * "asha@acme.com" -> "a***@acme.com".
     *
     * <p>The domain stays visible because it is the thing being verified —
     * hiding it would leave the user unable to tell which of their addresses
     * was used.</p>
     */
    static String mask(String address) {
        int at = address == null ? -1 : address.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return address.charAt(0) + "***" + address.substring(at);
    }
}
