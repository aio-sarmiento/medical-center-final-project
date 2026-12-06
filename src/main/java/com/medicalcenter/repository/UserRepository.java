package com.medicalcenter.repository;

import com.medicalcenter.model.User;

import java.nio.file.Path;

public class UserRepository extends JsonRepository<User> {

    /** Memory only: nothing is written to disk (used by tests). */
    public UserRepository() {
        super(User.class, null);
    }

    /** Loads and saves users.json in the given data folder. */
    public UserRepository(Path dataDir) {
        super(User.class, dataDir.resolve("users.json"));
    }

    @Override
    protected String idOf(User entity) {
        return entity.getUsername();
    }
}
