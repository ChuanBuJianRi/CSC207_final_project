package interface_adapter.profile;

import entity.UserProfile;
import use_case.profile.ProfileInputBoundary;

/** Updates displayed state only after persistence succeeds. */
public final class ProfileController {
    private final ProfileInputBoundary profiles;
    private UserProfile current;
    public ProfileController(ProfileInputBoundary profiles) {
        this.profiles = profiles;
        current = profiles.load();
    }
    public UserProfile current() { return current; }
    public void save(String name, String city, String region, String country) {
        current = profiles.save(name, city, region, country);
    }
    public void clear() {
        profiles.clear();
        current = UserProfile.empty();
    }
}
