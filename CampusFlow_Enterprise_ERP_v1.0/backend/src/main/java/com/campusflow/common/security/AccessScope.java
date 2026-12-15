package com.campusflow.common.security;

/**
 * Record-level restriction attached to a permission on a role.
 * ALL: every record in the institution; CAMPUS: user's campuses;
 * DEPARTMENT: user's department; ASSIGNED: classes/subjects assigned to the
 * teacher; OWN: the user's own records; CHILDREN: a guardian's linked children.
 */
public enum AccessScope {
    ALL(5), CAMPUS(4), DEPARTMENT(3), ASSIGNED(2), CHILDREN(1), OWN(0);

    private final int breadth;
    AccessScope(int breadth) { this.breadth = breadth; }

    public AccessScope broadest(AccessScope other) { return other == null || breadth >= other.breadth ? this : other; }
}
