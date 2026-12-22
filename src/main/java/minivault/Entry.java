package minivault;

import java.time.LocalDate;

/**
 * One saved login.
 *
 * @param totp    the secret for two-factor codes, or "" if the login has none
 * @param changed when the password was last changed
 */
public record Entry(String site, String username, String password, String notes, String totp, LocalDate changed) {
    public Entry {
        site = site.strip();
        username = username.strip();
        totp = Totp.clean(totp);
        if (site.isEmpty() || password.isEmpty()) {
            throw new IllegalArgumentException("Enter a website and a password.");
        }
        if (site.length() > 200 || username.length() > 200 || password.length() > 1000 || notes.length() > 5000) {
            throw new IllegalArgumentException("That is too long.");
        }
    }

    public Entry(String site, String username, String password) {
        this(site, username, password, "", "", LocalDate.now());
    }

    public boolean hasTotp() {
        return !totp.isEmpty();
    }

    /** Leaves the secrets out, so they can never end up in a log by accident. */
    @Override
    public String toString() {
        return "Entry[" + site + ", " + username + "]";
    }
}
