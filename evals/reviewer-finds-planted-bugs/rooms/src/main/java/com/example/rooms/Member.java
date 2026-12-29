package com.example.rooms;

/**
 * A member of the shared office.
 *
 * @param companyId the company that pays for the member, or null for a private person
 * @param companyAdmin whether the member is the administrator of this company
 */
public record Member(Long id, String email, Long companyId, boolean companyAdmin) {

    @Override
    public String toString() {
        return "Member[id=" + id + "]";
    }
}
