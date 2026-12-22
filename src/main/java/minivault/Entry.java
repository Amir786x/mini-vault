package minivault;

/** One saved login. */
public record Entry(String site, String username, String password) {
    public Entry {
        site = site.strip();
        username = username.strip();
        if (site.isEmpty() || password.isEmpty()) {
            throw new IllegalArgumentException("Enter a website and a password.");
        }
        if (site.length() > 200 || username.length() > 200 || password.length() > 1000) {
            throw new IllegalArgumentException("That is too long.");
        }
    }

    /** Leaves the password out, so it can never end up in a log by accident. */
    @Override
    public String toString() {
        return "Entry[" + site + ", " + username + "]";
    }
}
