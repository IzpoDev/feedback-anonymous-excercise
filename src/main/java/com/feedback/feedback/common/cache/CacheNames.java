package com.feedback.feedback.common.cache;

public final class CacheNames {

    private CacheNames() {
        throw new IllegalStateException("Utility class");
    }

    public static final String ALL_KEY = "all";

    public static final String USER_DETAILS = "userDetails";
    public static final String OWNERS = "owners";
    public static final String USER_BY_ID = "userById";
    public static final String USERS_ACTIVE = "usersActive";

    public static final String FEEDBACKS_BY_RECIPIENT = "feedbacksByRecipient";
    public static final String FEEDBACK_BY_ID = "feedbackById";

    public static final String ROLES_ALL = "rolesAll";
    public static final String ROLE_BY_ID = "roleById";

    public static final String PRIVILEGES_ALL = "privilegesAll";
    public static final String PRIVILEGE_BY_ID = "privilegeById";
    public static final String ROLES_PRIVILEGES = "rolesPrivileges";
}
