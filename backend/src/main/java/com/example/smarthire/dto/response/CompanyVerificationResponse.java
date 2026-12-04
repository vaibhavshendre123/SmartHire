package com.example.smarthire.dto.response;

import java.time.LocalDateTime;

/**
 * The state of a company's domain verification.
 *
 * <p>Returned by both the request and the confirm endpoint, because from the
 * caller's side they are the same question asked twice: "where am I in this
 * process?". One shape means the UI renders one screen.</p>
 */
public class CompanyVerificationResponse {

    private boolean verified;

    /** The company's verification status, as a name. */
    private String status;

    /**
     * The address the last code went to, with the local part masked.
     *
     * <p>Masked because this response is rendered on a page that may be
     * shoulder-surfed, and the recipient already knows which address they
     * used — enough of it to recognise, not enough to harvest.</p>
     */
    private String sentTo;

    private LocalDateTime expiresAt;

    private int attemptsRemaining;

    public boolean isVerified() { return verified; }
    public void setVerified(boolean verified) { this.verified = verified; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSentTo() { return sentTo; }
    public void setSentTo(String sentTo) { this.sentTo = sentTo; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
    public int getAttemptsRemaining() { return attemptsRemaining; }
    public void setAttemptsRemaining(int attemptsRemaining) { this.attemptsRemaining = attemptsRemaining; }
}
