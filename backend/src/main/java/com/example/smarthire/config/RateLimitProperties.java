package com.example.smarthire.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tunables for request rate limiting. All values can be overridden per
 * environment without a rebuild.
 */
@ConfigurationProperties(prefix = "rate-limit")
public class RateLimitProperties {

    /** Master switch — off for load tests that deliberately hammer the API. */
    private boolean enabled = true;

    /** Login + registration attempts per client per minute. */
    private int authPerMinute = 10;

    /** Job applications per client per minute. */
    private int applyPerMinute = 30;

    /** Job listing/search requests per client per minute. */
    private int searchPerMinute = 120;

    /**
     * Trust {@code X-Forwarded-For} when identifying the client. Only turn
     * this on when a proxy you control sets the header — otherwise a caller
     * can spoof their way out of a limit by sending it themselves.
     */
    private boolean useForwardedFor = false;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public int getAuthPerMinute() { return authPerMinute; }
    public void setAuthPerMinute(int authPerMinute) { this.authPerMinute = authPerMinute; }
    public int getApplyPerMinute() { return applyPerMinute; }
    public void setApplyPerMinute(int applyPerMinute) { this.applyPerMinute = applyPerMinute; }
    public int getSearchPerMinute() { return searchPerMinute; }
    public void setSearchPerMinute(int searchPerMinute) { this.searchPerMinute = searchPerMinute; }
    public boolean isUseForwardedFor() { return useForwardedFor; }
    public void setUseForwardedFor(boolean useForwardedFor) { this.useForwardedFor = useForwardedFor; }
}
