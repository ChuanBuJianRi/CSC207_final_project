package use_case.profile;

import entity.UserProfile;

public interface ProfileInputBoundary {
    UserProfile load();
    UserProfile save(String name, String city, String region, String country);
    void clear();
}
