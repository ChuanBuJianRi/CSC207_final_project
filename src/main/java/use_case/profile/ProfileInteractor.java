package use_case.profile;

import entity.UserProfile;

public final class ProfileInteractor implements ProfileInputBoundary {
    private final ProfileDataAccess profiles;

    public ProfileInteractor(ProfileDataAccess profiles) { this.profiles = profiles; }
    @Override public UserProfile load() { return profiles.load(); }
    @Override public void clear() { profiles.clear(); }

    @Override public UserProfile save(String name, String city, String region, String country) {
        UserProfile profile = new UserProfile(name, city, region, country);
        if (profile.isEmpty() || profile.getName().length() > 80
                || profile.getName().chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Enter a display name of 1–80 characters without line breaks.");
        }
        if (profile.getCity().isEmpty() != profile.getCountry().isEmpty()
                || (profile.getCountry().isEmpty() && !profile.getRegion().isEmpty())) {
            throw new IllegalArgumentException("Choose a complete location, or clear the location.");
        }
        profiles.save(profile);
        return profile;
    }
}
