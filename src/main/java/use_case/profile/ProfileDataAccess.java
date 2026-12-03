package use_case.profile;

import entity.UserProfile;

public interface ProfileDataAccess {
    UserProfile load();
    void save(UserProfile profile);
    void clear();
}
