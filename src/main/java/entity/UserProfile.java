package entity;

/** A local workspace profile, separate from network credentials or authentication. */
public final class UserProfile {
    private final String name;
    private final String city;
    private final String region;
    private final String country;

    public UserProfile(String name, String city, String region, String country) {
        this.name = clean(name);
        this.city = clean(city);
        this.region = clean(region);
        this.country = clean(country);
    }

    private static String clean(String value) { return value == null ? "" : value.strip(); }
    public static UserProfile empty() { return new UserProfile("", "", "", ""); }
    public String getName() { return name; }
    public String getCity() { return city; }
    public String getRegion() { return region; }
    public String getCountry() { return country; }
    public boolean isEmpty() { return name.isEmpty(); }
}
